(ns geren-ca-back.carteira
  (:require [clojure.string :as string])
  (:import [java.math BigDecimal]
           [java.time LocalDate]
           [java.time.format DateTimeParseException]))

(def historicoMeses 3)

(defonce transacoes (atom '()))

(defn- parseData [data]
  (when (string? data)
    (try
      (LocalDate/parse data)
      (catch DateTimeParseException _ nil))))

(defn dataNoHistorico? [data hoje]
  (let [dataParsed (parseData data)
        inicio (.minusMonths hoje historicoMeses)]
    (and dataParsed
         (not (.isBefore dataParsed inicio))
         (not (.isAfter dataParsed hoje)))))

(defn calcularTotal [precoUnitario quantidade]
  (.multiply (bigdec precoUnitario) (bigdec quantidade)))

(defn- normalizarTicker [ticker]
  (when (and (string? ticker) (not (string/blank? ticker)))
    (string/upper-case (string/trim ticker))))

(defn- normalizarPreco [preco]
  (when (or (string? preco) (number? preco))
    (try
      (let [precoDecimal (bigdec preco)]
        (when (pos? (.signum ^BigDecimal precoDecimal))
          precoDecimal))
      (catch NumberFormatException _ nil))))

(defn- variacaoDoDia [operacoes]
  (reduce +
          0
          (map (fn [operacao]
                 (if (= :compra (:tipo operacao))
                   (:quantidade operacao)
                   (- (:quantidade operacao))))
               operacoes)))

(defn- historicoNaoNegativo? [operacoes]
  (->> operacoes
       (group-by :data)
       (sort-by key)
       (reductions (fn [saldo [_ operacoesDoDia]]
                     (+ saldo (variacaoDoDia operacoesDoDia)))
                   0)
       rest
       (every? #(not (neg? %)))))

(defn- carteiraConsistente? [transacoes]
  (every? (fn [[_ operacoes]]
            (historicoNaoNegativo? operacoes))
          (group-by :ticker transacoes)))

(defn validarTransacao [transacoes tipo dados precoUnitario hoje]
  (let [ticker (normalizarTicker (:ticker dados))
        data (parseData (:data dados))
        quantidade (:quantidade dados)
        preco (normalizarPreco precoUnitario)]
    (cond
      (not (#{:compra :venda} tipo))
      {:erro {:codigo :tipo-invalido
              :mensagem "O tipo da transação deve ser compra ou venda."}}

      (nil? ticker)
      {:erro {:codigo :ticker-invalido
              :mensagem "Informe o ticker da ação."}}

      (not (and (integer? quantidade) (pos? quantidade)))
      {:erro {:codigo :quantidade-invalida
              :mensagem "A quantidade deve ser um inteiro positivo."}}

      (not (dataNoHistorico? (:data dados) hoje))
      {:erro {:codigo :data-fora-do-historico
              :mensagem "A data deve estar nos últimos três meses e não pode ser futura."}}

      (nil? preco)
      {:erro {:codigo :preco-invalido
              :mensagem "Não foi possível obter um preço válido para a ação."}}

      :else
      (let [transacao {:tipo tipo
                       :ticker ticker
                       :data (.toString data)
                       :quantidade quantidade
                       :preco-unitario preco
                       :valor-total (calcularTotal preco quantidade)}
            transacoesPropostas (conj transacoes transacao)]
        (if (carteiraConsistente? transacoesPropostas)
          {:ok transacao} 
          {:erro {:codigo :venda-excede-saldo
                  :mensagem "A venda excede a quantidade de ações disponível na data informada."}})))))

(defn registrarTransacao! [tipo dados precoUnitario]
  (let [hoje (LocalDate/now)
        [anteriores atuais] (swap-vals! transacoes
                                       (fn [estado]
                                         (let [resultado (validarTransacao estado
                                                                           tipo
                                                                           dados
                                                                           precoUnitario
                                                                           hoje)]
                                           (if-let [transacao (:ok resultado)]
                                             (conj estado transacao)
                                             estado))))]
    (if (= anteriores atuais)
      (validarTransacao anteriores tipo dados precoUnitario hoje)
      {:ok (first atuais)})))

(defn extratoPeriodo [transacoes inicio fim]
  (->> transacoes
       (filter (fn [transacao]
                 (and (<= (compare inicio (:data transacao)) 0)
                      (<= (compare (:data transacao) fim) 0))))
       (sort-by :data)
       vec))

(defn saldoCarteira [transacoes]
  (->> transacoes
       (group-by :ticker)
       (map (fn [[ticker operacoes]]
              {:ticker ticker
               :quantidade (reduce + (map (fn [operacao]
                                            (if (= :compra (:tipo operacao))
                                              (:quantidade operacao)
                                              (- (:quantidade operacao))))
                                          operacoes))}))
       (filter #(pos? (:quantidade %)))
       (sort-by :ticker)
       vec))
