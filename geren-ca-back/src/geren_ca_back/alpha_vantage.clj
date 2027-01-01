(ns geren-ca-back.alpha-vantage
  (:require [cheshire.core :as json]
            [clj-http.client :as http]
            [clojure.string :as string]
            [geren-ca-back.carteira :as carteira])
  (:import [java.time LocalDate]
           [java.time.format DateTimeParseException]))

(def simbolosBrasileiros
  {"ITUB4" "ITUB4.SAO"
   "BBDC4" "BBDC4.SAO"
   "BBAS3" "BBAS3.SAO"
   "SANB11" "SANB11.SAO"
   "BPAC11" "BPAC11.SAO"})

(def nomesInstituicoes
  {"ITUB4" "Itaú Unibanco"
   "BBDC4" "Bradesco"
   "BBAS3" "Banco do Brasil"
   "SANB11" "Santander Brasil"
   "BPAC11" "BTG Pactual"
   "JPM" "JPMorgan Chase"
   "BAC" "Bank of America"
   "GS" "Goldman Sachs"})

(defonce seriesCache (atom {}))
(defonce overviewCache (atom {}))
(defonce ultimoInicioRequisicaoMs (atom nil))
(defonce requisicoesLock (Object.))

(def intervaloMinimoRequisicaoMs 1100)

(defn simboloAlphaVantage [ticker]
  (let [tickerNormalizado (string/upper-case (string/trim ticker))]
    (or (get simbolosBrasileiros tickerNormalizado)
        tickerNormalizado)))

(defn nomeInstituicao [ticker]
  (get nomesInstituicoes
       (string/upper-case (string/trim ticker))))

(defn- apiKey []
  (or (System/getenv "ALPHAVANTAGE_API_KEY")
      (throw (ex-info "A variável ALPHAVANTAGE_API_KEY não está definida."
                      {:codigo :chave-api-ausente}))))

(defn- buscarJson! [parametros]
  (let [chave (apiKey)
        resposta (locking requisicoesLock
                   (let [agora (System/currentTimeMillis)
                         ultimo @ultimoInicioRequisicaoMs
                         intervalo (if ultimo (- agora ultimo) 0)
                         espera (max 0 (- intervaloMinimoRequisicaoMs intervalo))]
                     (when (pos? espera)
                       (Thread/sleep espera))
                     (reset! ultimoInicioRequisicaoMs
                             (System/currentTimeMillis))
                     (http/get "https://www.alphavantage.co/query"
                               {:query-params (assoc parametros :apikey chave)
                                :as :text
                                :throw-exceptions false
                                :socket-timeout 10000
                                :connection-timeout 10000})))
        status (:status resposta)]
    (when-not (<= 200 status 299)
      (throw (ex-info "A Alpha Vantage não respondeu com sucesso."
                      {:codigo :falha-api-externa
                       :status status})))
    (let [dados (json/parse-string (:body resposta))]
      (when-let [mensagem (or (get dados "Error Message")
                              (get dados "Note")
                              (get dados "Information"))]
        (throw (ex-info (str "A Alpha Vantage informou: " mensagem)
                        {:codigo :erro-api-externa})))
      dados)))

(defn- carregarSeries! [simbolo]
  (or (get @seriesCache simbolo)
      (let [resposta (buscarJson! {:function "TIME_SERIES_DAILY"
                                   :symbol simbolo
                                   :outputsize "compact"})
            series (get resposta "Time Series (Daily)")]
        (when-not (map? series)
          (throw (ex-info "A Alpha Vantage não retornou a série diária da ação."
                          {:codigo :serie-diaria-ausente
                           :simbolo simbolo})))
        (swap! seriesCache assoc simbolo series)
        series)))

(defn- carregarOverview! [simbolo]
  (or (get @overviewCache simbolo)
      (let [resposta (buscarJson! {:function "OVERVIEW"
                                   :symbol simbolo})]
        (when (string/blank? (get resposta "Name"))
          (throw (ex-info "A Alpha Vantage não retornou o nome da empresa."
                          {:codigo :nome-empresa-ausente
                           :simbolo simbolo})))
        (swap! overviewCache assoc simbolo resposta)
        resposta)))

(defn- overviewDaInstituicao [ticker simbolo]
  (or (when-let [nome (nomeInstituicao ticker)]
        {"Name" nome})
      (carregarOverview! simbolo)))

(defn parsearCotacao [ticker data series overview]
  (let [registro (get series data)
        numero (fn [campo]
                 (when-let [valor (get registro campo)]
                   (try
                     (bigdec valor)
                     (catch NumberFormatException _ nil))))
        abertura (numero "1. open")
        maxima (numero "2. high")
        minima (numero "3. low")
        fechamento (numero "4. close")]
    (when-not registro
      (throw (ex-info "Não há cotação disponível exatamente para essa data."
                      {:codigo :cotacao-da-data-ausente
                       :ticker ticker
                       :data data})))
    (when-not (and abertura maxima minima fechamento)
      (throw (ex-info "A Alpha Vantage retornou dados incompletos para a cotação."
                      {:codigo :cotacao-incompleta
                       :ticker ticker
                       :data data})))
    {:ticker ticker
     :nome (or (get overview "Name")
               (nomeInstituicao ticker))
     :data data
     :ultimo-preco fechamento
     :preco-maximo maxima
     :preco-minimo minima
     :preco-abertura abertura
     :preco-fechamento fechamento
     :hora nil}))

(defn cotacaoHistorica [ticker data]
  (let [hoje (LocalDate/now)
        simbolo (simboloAlphaVantage ticker)]
    (when-not (carteira/dataNoHistorico? data hoje)
      (throw (ex-info "A data deve estar nos últimos três meses e não pode ser futura."
                      {:codigo :data-fora-do-historico
                       :ticker ticker
                       :data data})))
    (try
      (LocalDate/parse data)
      (catch DateTimeParseException _
        (throw (ex-info "A data deve estar no formato YYYY-MM-DD."
                        {:codigo :data-invalida
                         :data data}))))
    (parsearCotacao ticker
                    data
                    (carregarSeries! simbolo)
                    (overviewDaInstituicao ticker simbolo))))

(defn cotacaoMaisRecente [ticker]
  (let [simbolo (simboloAlphaVantage ticker)
        series (carregarSeries! simbolo)
        data (last (sort (keys series)))]
    (when-not data
      (throw (ex-info "A Alpha Vantage não retornou cotações diárias."
                      {:codigo :serie-diaria-vazia
                       :simbolo simbolo})))
    (parsearCotacao ticker
                    data
                    series
                    (overviewDaInstituicao ticker simbolo))))
