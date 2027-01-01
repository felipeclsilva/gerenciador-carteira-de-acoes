(ns geren-ca-back.alpha-vantage-test
  (:require [clojure.test :refer :all]
            [geren-ca-back.alpha-vantage :as alphaVantage]))

(deftest mapearTickersDeInstituicoesDeReferencia
  (is (= "ITUB4.SAO" (alphaVantage/simboloAlphaVantage "ITUB4")))
  (is (= "BBDC4.SAO" (alphaVantage/simboloAlphaVantage "bbdc4")))
  (is (= "JPM" (alphaVantage/simboloAlphaVantage "jpm")))
  (is (= "Itaú Unibanco" (alphaVantage/nomeInstituicao "itub4")))
  (is (= "Goldman Sachs" (alphaVantage/nomeInstituicao "GS"))))

(deftest converterCotacaoDiariaParaFormatoDaAplicacao
  (let [cotacao (alphaVantage/parsearCotacao
                 "ITUB4"
                 "2026-12-04"
                 {"2026-12-04" {"1. open" "10.10"
                                "2. high" "10.50"
                                "3. low" "10.00"
                                "4. close" "10.40"}}
                 {"Name" "Itau Unibanco Holding SA"})]
    (is (= "Itau Unibanco Holding SA" (:nome cotacao)))
    (is (= (bigdec "10.40") (:ultimo-preco cotacao)))
    (is (= (bigdec "10.40") (:preco-fechamento cotacao)))
    (is (nil? (:hora cotacao)))))

(deftest falharSemCotacaoDaDataExata
  (is (= :cotacao-da-data-ausente
         (try
           (alphaVantage/parsearCotacao
            "ITUB4"
            "2026-12-05"
            {"2026-12-04" {"4. close" "10.40"}}
            {"Name" "Itau Unibanco Holding SA"})
           nil
           (catch clojure.lang.ExceptionInfo erro
             (:codigo (ex-data erro)))))))
