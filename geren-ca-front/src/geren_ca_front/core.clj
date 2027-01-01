(ns geren-ca-front.core
  (:require [cheshire.core :as json]
            [clj-http.client :as http]
            [clojure.string :as string])
  (:import [java.text NumberFormat]
           [java.util Locale]))

(defn- apiBaseUrl []
  (let [configuredUrl (System/getenv "GEREN_CA_BACK_URL")]
    (string/replace
     (if (string/blank? configuredUrl)
       "http://localhost:3000"
       configuredUrl)
     #"/+$"
     "")))

(defn chamarApi! [metodo caminho opcoes]
  (let [url (str (apiBaseUrl) caminho)
        configuracao (merge {:as :text
                             :accept :json
                             :throw-exceptions false}
                            opcoes)
        resposta (case metodo
                   :get (http/get url configuracao)
                   :post (http/post url configuracao)
                   (throw (ex-info "Método HTTP não suportado."
                                   {:metodo metodo})))
        status (:status resposta)
        corpo (if (string/blank? (:body resposta))
                {}
                (json/parse-string (:body resposta) true))]
    (if (<= 200 status 299)
      corpo
      (throw (ex-info (or (get-in corpo [:erro :mensagem])
                          (str "A API retornou HTTP " status "."))
                      {:status status
                       :resposta corpo})))))

(defn- moeda [valor]
  (let [formatador (NumberFormat/getCurrencyInstance
                    (Locale/forLanguageTag "pt-BR"))]
    (-> (.format formatador valor)
        (string/replace "\u00a0" " ")
        (string/replace "\u202f" " "))))

(defn formatarCotacao [acao]
  (string/join
   "\n"
   [(str "Ação: " (:ticker acao) " - " (:nome acao))
    (str "Data da cotação: " (:data acao))
    (str "Último preço: " (moeda (:ultimo-preco acao)))
    (str "Máxima: " (moeda (:preco-maximo acao)))
    (str "Mínima: " (moeda (:preco-minimo acao)))
    (str "Abertura: " (moeda (:preco-abertura acao)))
    (str "Fechamento: " (moeda (:preco-fechamento acao)))
    (str "Hora: " (or (:hora acao) "não informada (cotação diária)"))]))

(defn- formatarTransacao [transacao]
  (let [tipo (:tipo transacao)
        tipoTexto (if (keyword? tipo) (name tipo) tipo)]
    (str (:data transacao)
         " | " (string/upper-case tipoTexto)
         " | " (:ticker transacao)
         " | " (:quantidade transacao) " ações"
         " | preço unitário " (moeda (:preco-unitario transacao))
         " | total " (moeda (:valor-total transacao)))))

(defn formatarExtrato [transacoes]
  (if (seq transacoes)
    (string/join "\n" (map formatarTransacao transacoes))
    "Nenhuma transação encontrada nesse período."))

(defn formatarSaldo [posicoes]
  (if (seq posicoes)
    (string/join "\n"
                 (map (fn [posicao]
                        (str (:ticker posicao) ": "
                             (:quantidade posicao) " ações"))
                      posicoes))
    "A carteira está vazia."))

(defn- lerValor [rotulo]
  (print rotulo)
  (flush)
  (read-line))

(defn- lerQuantidade []
  (let [valor (lerValor "Quantidade: ")]
    (try
      (Long/parseLong valor)
      (catch NumberFormatException _
        (throw (ex-info "Digite a quantidade usando um número inteiro."
                        {:campo :quantidade}))))))

(defn- executarOperacao [opcao]
  (case opcao
    "1" (let [ticker (lerValor "Ticker: ")
              resposta (chamarApi! :get
                                    (str "/acao/" ticker)
                                    {})]
          (println (formatarCotacao (:acao resposta))))

    "2" (let [dados {:ticker (lerValor "Ticker: ")
                     :data (lerValor "Data (YYYY-MM-DD): ")
                     :quantidade (lerQuantidade)}
              resposta (chamarApi! :post
                                    "/transacoes/compra"
                                    {:content-type :json
                                     :body (json/generate-string dados)})]
          (println "Compra registrada:")
          (println (formatarTransacao (:transacao resposta))))

    "3" (let [dados {:ticker (lerValor "Ticker: ")
                     :data (lerValor "Data (YYYY-MM-DD): ")
                     :quantidade (lerQuantidade)}
              resposta (chamarApi! :post
                                    "/transacoes/venda"
                                    {:content-type :json
                                     :body (json/generate-string dados)})]
          (println "Venda registrada:")
          (println (formatarTransacao (:transacao resposta))))

    "4" (let [inicio (lerValor "Data inicial (YYYY-MM-DD): ")
              fim (lerValor "Data final (YYYY-MM-DD): ")
              resposta (chamarApi! :get
                                    "/transacoes"
                                    {:query-params {:inicio inicio :fim fim}})]
          (println "Extrato:")
          (println (formatarExtrato (:transacoes resposta))))

    "5" (let [resposta (chamarApi! :get "/saldo" {})]
          (println "Saldo da carteira:")
          (println (formatarSaldo (:saldo resposta))))))

(defn- imprimirBoasVindas []
  (println "Seja bem-vindo a Investinator.")
  (println "Gerencie sua Carteira de Ações de maneira rápida e simples."))

(defn- imprimirMenu []
  (println)
  (println "Digite o número da operação desejada:")
  (println "1. Consultar dados de uma ação")
  (println "2. Registrar compra de ações")
  (println "3. Registrar venda de ações")
  (println "4. Exibir extrato por período")
  (println "5. Exibir saldo da carteira")
  (println "0. Sair")
  (print "> ")
  (flush))

(defn- menuLoop []
  (imprimirMenu)
  (let [opcao (read-line)]
    (cond
      (nil? opcao)
      (println "Encerrando o Investinator.")

      (= opcao "0")
      (println "Até mais!")

      (contains? #{"1" "2" "3" "4" "5"} opcao)
      (do
        (try
          (executarOperacao opcao)
          (catch clojure.lang.ExceptionInfo erro
            (println (str "Não foi possível concluir a operação: "
                          (.getMessage erro)))))
        (recur))

      :else
      (do
        (println "Opção inválida. Escolha uma opção de 0 a 5.")
        (recur)))))

(defn -main
  [& args]
  (imprimirBoasVindas)
  (menuLoop))
