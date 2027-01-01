(ns geren-ca-front.core-test
  (:require [clojure.test :refer :all]
            [clj-http.client :as http]
            [geren-ca-front.core :as front]))

(deftest formatarSaldoEExtratoVazios
  (is (= "A carteira está vazia."
         (front/formatarSaldo [])))
  (is (= "Nenhuma transação encontrada nesse período."
         (front/formatarExtrato []))))

(deftest formatarDadosDeCarteira
  (is (= "PETR4: 12 ações"
         (front/formatarSaldo [{:ticker "PETR4" :quantidade 12}])))
  (is (re-find #"COMPRA \| PETR4 \| 12 ações"
               (front/formatarExtrato
                [{:tipo "compra"
                  :ticker "PETR4"
                  :data "2026-12-04"
                  :quantidade 12
                  :preco-unitario 10.00
                  :valor-total 120.00}])))
  (is (re-find #"R\$ 10,00"
               (front/formatarExtrato
                [{:tipo "compra"
                  :ticker "PETR4"
                  :data "2026-12-04"
                  :quantidade 1
                  :preco-unitario 10.00
                  :valor-total 10.00}]))))

(deftest chamarApiLeEDecodificaJsonSemFazerChamadaReal
  (with-redefs [http/get (fn [url opcoes]
                           (is (= "http://localhost:3000/saldo" url))
                           (is (= :json (:accept opcoes)))
                           {:status 200
                            :body "{\"saldo\":[{\"ticker\":\"PETR4\",\"quantidade\":12}]}"} )]
    (is (= [{:ticker "PETR4" :quantidade 12}]
           (:saldo (front/chamarApi! :get "/saldo" {}))))))

(deftest exibirBoasVindasUmaVezERepetirApenasOMenu
  (let [entradas (atom ["opcao-invalida" "0"])
        ler-entrada (fn []
                      (let [entrada (first @entradas)]
                        (swap! entradas rest)
                        entrada))
        saida (with-redefs [clojure.core/read-line ler-entrada]
                (with-out-str
                  (front/-main)))]
    (is (= 1 (count (re-seq #"Seja bem-vindo a Investinator" saida))))
    (is (= 2 (count (re-seq #"Digite o número da operação desejada" saida))))))
