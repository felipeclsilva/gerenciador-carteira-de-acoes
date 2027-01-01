(defproject geren-ca-front "0.1.0-SNAPSHOT"
  :description "Interface de linha de comando do Gerenciador de Carteira de Ações"
  :license {:name "EPL-2.0 OR GPL-2.0-or-later WITH Classpath-exception-2.0"
            :url "https://www.eclipse.org/legal/epl-2.0/"}
  :dependencies [[org.clojure/clojure "1.12.2"]
                 [cheshire "5.8.1"]
                 [clj-http "3.9.1"]]
  :main ^:skip-aot geren-ca-front.core
  :target-path "target/%s"
  :profiles {:uberjar {:aot :all
                       :jvm-opts ["-Dclojure.compiler.direct-linking=true"]}})