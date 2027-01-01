(ns geren-ca-back.handler-test
  (:require [cheshire.core :as json]
            [clojure.test :refer :all]
            [geren-ca-back.alpha-vantage :as alphaVantage]
            [geren-ca-back.carteira :as carteira]
            [geren-ca-back.handler :refer :all]
            [ring.mock.request :as mock])
  (:import [java.time LocalDate]))

(defn- respostaJson [response]
  (json/parse-string (:body response) true))

(defn- dataHaDias [dias]
  (.toString (.minusDays (LocalDate/now) dias)))

(defn- requisicaoJson [metodo caminho dados]
  (-> (mock/request metodo caminho)
      (mock/content-type "application/json")
      (mock/body (json/generate-string dados))))

(deftest consultarAcaoComCotacaoDaDataSolicitada
  (let [data (dataHaDias 1)
        cotacao {:ticker "PETR4" :data data :preco-fechamento (bigdec "10.25")}]
    (with-redefs [alphaVantage/cotacaoHistorica (fn [_ dataInformada]
                                                  (is (= data dataInformada))
                                                    cotacao)]
      (let [response (app (mock/request :get (str "/acao/PETR4?data=" data)))]
        (is (= 200 (:status response)))
        (is (= "PETR4" (get-in (respostaJson response) [:acao :ticker])))
        (is (= data (get-in (respostaJson response) [:acao :data])))
        (is (== 10.25
                (get-in (respostaJson response) [:acao :preco-fechamento])))))))

(deftest registrarCompraEVendaERecusarVendaExcessiva
  (let [data (dataHaDias 2)]
    (reset! carteira/transacoes '())
    (with-redefs [alphaVantage/cotacaoHistorica
                  (fn [ticker dataInformada]
                    {:ticker ticker
                     :data dataInformada
                     :preco-fechamento (bigdec "10.00")})]
      (let [compra (app (requisicaoJson
                         :post
                         "/transacoes/compra"
                         {:ticker "PETR4" :data data :quantidade 100}))
            vendaExcessiva (app (requisicaoJson
                                  :post
                                  "/transacoes/venda"
                                  {:ticker "PETR4" :data data :quantidade 101}))
            vendaValida (app (requisicaoJson
                               :post
                               "/transacoes/venda"
                               {:ticker "PETR4"
                                :data (dataHaDias 1)
                                :quantidade 40}))]
        (is (= 201 (:status compra)))
        (is (== 1000.00
                (get-in (respostaJson compra) [:transacao :valor-total])))
        (is (= 422 (:status vendaExcessiva)))
        (is (= 201 (:status vendaValida)))
        (is (= [{:ticker "PETR4" :quantidade 60}]
               (:saldo (respostaJson (app (mock/request :get "/saldo"))))))))))

(deftest consultarExtratoComLimitesInclusivos
  (let [data (dataHaDias 3)
        operacao {:tipo :compra
                  :ticker "PETR4"
                  :data data
                  :quantidade 5
                  :preco-unitario (bigdec "10.00")
                  :valor-total (bigdec "50.00")}]
    (reset! carteira/transacoes (list operacao))
    (let [response (app (mock/request :get
                                      (str "/transacoes?inicio=" data "&fim=" data)))]
      (is (= 200 (:status response)))
      (is (= 1 (count (:transacoes (respostaJson response)))))
      (is (= "compra" (get-in (respostaJson response) [:transacoes 0 :tipo])))
      (is (= data (get-in (respostaJson response) [:transacoes 0 :data])))
      (is (== 50.00
              (get-in (respostaJson response)
                      [:transacoes 0 :valor-total])))))
  (let [response (app (mock/request :get "/transacoes?inicio=2026-12-10&fim=2026-12-01"))]
    (is (= 400 (:status response)))
    (is (= "periodo-invalido"
           (get-in (respostaJson response) [:erro :codigo])))))

(deftest notFoundEEndpointDeSaudeRetornamJson
  (let [root (app (mock/request :get "/"))
        missing (app (mock/request :get "/inexistente"))]
    (is (= 200 (:status root)))
    (is (= "API do Gerenciador de Carteira de Ações"
           (get-in (respostaJson root) [:mensagem])))
    (is (= 404 (:status missing)))
    (is (= "rota-nao-encontrada"
           (get-in (respostaJson missing) [:erro :codigo])))))
