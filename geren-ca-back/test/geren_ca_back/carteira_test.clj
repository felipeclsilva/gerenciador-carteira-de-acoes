(ns geren-ca-back.carteira-test
  (:require [clojure.test :refer :all]
            [geren-ca-back.carteira :as carteira])
  (:import [java.time LocalDate]))

(def hoje (LocalDate/now))

(defn- dataHaDias [dias]
  (.toString (.minusDays hoje dias)))

(defn- operacao [tipo data quantidade]
  {:tipo tipo
   :ticker "PETR4"
   :data data
   :quantidade quantidade
   :preco-unitario (bigdec "10.00")
   :valor-total (bigdec (* 10 quantidade))})

(deftest calcularTotalComPrecisaoDecimal
  (is (= (bigdec "123.50")
         (carteira/calcularTotal "12.35" 10))))

(deftest aceitarDataNoLimiteDeHistoricoDeTresMeses
  (let [limite (.toString (.minusMonths hoje carteira/historicoMeses))]
    (is (carteira/dataNoHistorico? limite hoje))
    (is (not (carteira/dataNoHistorico?
              (.toString (.minusDays (LocalDate/parse limite) 1))
              hoje)))))

(deftest validarTransacaoHistoricaENormalizarTicker
  (let [resultado (carteira/validarTransacao
                   '()
                   :compra
                   {:ticker " petr4 " :data (dataHaDias 2) :quantidade 10}
                   "12.35"
                   hoje)]
    (is (= "PETR4" (get-in resultado [:ok :ticker])))
    (is (= (bigdec "123.50") (get-in resultado [:ok :valor-total])))))

(deftest recusarVendaQueDeixaSaldoHistoricoNegativo
  (let [historico [(operacao :compra (dataHaDias 5) 100)
                   (operacao :venda (dataHaDias 3) 100)]
        resultado (carteira/validarTransacao
                   historico
                   :venda
                   {:ticker "PETR4" :data (dataHaDias 4) :quantidade 1}
                   "10.00"
                   hoje)]
    (is (= :venda-excede-saldo (get-in resultado [:erro :codigo])))))

(deftest extratoESaldoDaCarteira
  (let [operacoes [(operacao :compra (dataHaDias 5) 100)
                   (operacao :venda (dataHaDias 2) 25)]]
    (is (= 2 (count (carteira/extratoPeriodo
                     operacoes
                     (dataHaDias 5)
                     (dataHaDias 2)))))
    (is (= [{:ticker "PETR4" :quantidade 75}]
           (carteira/saldoCarteira operacoes)))))

(deftest registrarTransacaoMantemListaDeMapasNoAtom
  (let [estadoOriginal @carteira/transacoes]
    (try
      (reset! carteira/transacoes '())
      (let [resultado (carteira/registrarTransacao!
                       :compra
                       {:ticker "PETR4"
                        :data (dataHaDias 1)
                        :quantidade 10}
                       "10.00")]
        (is (:ok resultado))
        (is (list? @carteira/transacoes))
        (is (map? (first @carteira/transacoes))))
      (finally
        (reset! carteira/transacoes estadoOriginal)))))
