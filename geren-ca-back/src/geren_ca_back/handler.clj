(ns geren-ca-back.handler
  (:require [compojure.core :refer :all]
            [geren-ca-back.alpha-vantage :as alphaVantage]
            [geren-ca-back.carteira :as carteira]
            [ring.middleware.defaults :refer [api-defaults wrap-defaults]]
            [ring.middleware.json :refer [wrap-json-body wrap-json-response]])
  (:import [java.time LocalDate]
           [java.time.format DateTimeParseException]))

(defn- respostaErro [status codigo mensagem]
  {:status status
   :body {:erro {:codigo (name codigo)
                 :mensagem mensagem}}})

(defn- respostaExcecao [erro]
  (let [codigo (:codigo (ex-data erro))
        status (case codigo
                 (:data-invalida :data-fora-do-historico
                  :ticker-invalido :quantidade-invalida :tipo-invalido) 400
                 :venda-excede-saldo 422
                 :cotacao-da-data-ausente 404
                 :chave-api-ausente 500
                 502)]
    (respostaErro status (or codigo :erro-interno) (.getMessage erro))))

(defn- lerData [data]
  (when (string? data)
    (try
      (LocalDate/parse data)
      (catch DateTimeParseException _ nil))))

(defn- executar [f]
  (try
    (f)
    (catch clojure.lang.ExceptionInfo erro
      (respostaExcecao erro))))

(defn- registrar! [tipo dados]
  (executar
   (fn []
     (let [cotacao (alphaVantage/cotacaoHistorica
                    (:ticker dados)
                    (:data dados))
           resultado (carteira/registrarTransacao!
                      tipo
                      dados
                      (:preco-fechamento cotacao))]
       (if-let [transacao (:ok resultado)]
         {:status 201
          :body {:transacao transacao}}
         (let [{:keys [codigo mensagem]} (:erro resultado)
               status (if (= codigo :venda-excede-saldo) 422 400)]
           (respostaErro status codigo mensagem)))))))

(defn- respostaPeriodo [inicio fim]
  (let [inicioData (lerData inicio)
        fimData (lerData fim)]
    (cond
      (or (nil? inicioData) (nil? fimData))
      (respostaErro 400
                    :periodo-invalido
                    "Informe inicio e fim no formato YYYY-MM-DD.")

      (.isAfter inicioData fimData)
      (respostaErro 400
                    :periodo-invalido
                    "A data inicial não pode ser posterior à data final.")

      :else
      {:status 200
       :body {:transacoes (carteira/extratoPeriodo
                           @carteira/transacoes
                           inicio
                           fim)}})))

(defroutes appRoutes
  (GET "/" []
    {:status 200
     :body {:mensagem "API do Gerenciador de Carteira de Ações"}})

  (GET "/acao/:ticker" [ticker data]
    (executar
     (fn []
       {:status 200
        :body {:acao (if data
                       (alphaVantage/cotacaoHistorica ticker data)
                       (alphaVantage/cotacaoMaisRecente ticker))}})))

  (POST "/transacoes/compra" request
    (registrar! :compra (:body request)))

  (POST "/transacoes/venda" request
    (registrar! :venda (:body request)))

  (GET "/transacoes" [inicio fim]
    (respostaPeriodo inicio fim))

  (GET "/saldo" []
    {:status 200
     :body {:saldo (carteira/saldoCarteira @carteira/transacoes)}})

  (ANY "*" []
    (respostaErro 404 :rota-nao-encontrada "Endpoint não encontrado.")))

(def app
  (-> appRoutes
      (wrap-json-body {:keywords? true})
      wrap-json-response
      (wrap-defaults api-defaults)))
