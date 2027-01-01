(defproject geren-ca-back "0.1.0-SNAPSHOT"
  :description "API do Gerenciador de Carteira de Ações"
  :min-lein-version "2.0.0"
  :dependencies [[org.clojure/clojure "1.10.0"]
                 [compojure "1.6.1"]
                 [ring/ring-defaults "0.3.2"]
                 [cheshire "5.8.1"]
                 [clj-http "3.9.1"]
                 [ring/ring-json "0.4.0"]]
  :plugins [[lein-ring "0.12.5"]]
  :ring {:handler geren-ca-back.handler/app}
  :profiles
  {:dev {:dependencies [[javax.servlet/servlet-api "2.5"]
                        [ring/ring-mock "0.3.2"]]}})