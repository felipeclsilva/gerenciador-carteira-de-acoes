# geren-ca-front

Interface de linha de comando do Investinator, gerenciador de carteira de ações, escrita em
Clojure. O front-end envia requisições HTTP em JSON para o back-end.

## Pré-requisitos (Windows)

- Instale um JDK Java 8 ou superior, como o [Eclipse Temurin](https://adoptium.net/). Confirme que o comando `java -version` funciona no CMD.
- Instale o Leiningen, que fornece o comando `lein`. Se você já usa o Scoop, execute `scoop install leiningen`; com Chocolatey, execute `choco install lein`. As instruções e outras opções estão na [página de instalação do Leiningen](https://leiningen.org/#install) e na [lista de gerenciadores de pacotes](https://codeberg.org/leiningen/leiningen/wiki/Packaging).
- Confirme a instalação executando `lein --version` no CMD. Se o comando não for encontrado, feche e reabra o CMD depois de instalar o Leiningen; o diretório do executável precisa estar no `PATH`.

Não é necessário instalar Clojure nem baixar as bibliotecas do projeto separadamente: o Leiningen lê o `project.clj` de cada pasta e baixa as dependências na primeira execução. É necessária uma conexão com a internet nesse momento.

## CMD

1. Abra um CMD na pasta `geren-ca-back`
2. Configure [a chave da Alpha Vantage](https://www.alphavantage.co/support/#api-key) no CMD e inicie o back-end:

       chcp 1252
       set ALPHAVANTAGE_API_KEY=<SUA_CHAVE>
       lein ring server

3. Adendo: chcp 1252 serve para mudar a codificação de caracteres do CMD no Windows para o padrão Windows-1252 (ANSI Latim Ocidental), permitindo exibição caracteres como ç e á

4. Abra outro CMD na pasta `geren-ca-front` e execute:

       chcp 1252
       lein run

O front usa http://localhost:3000 por padrão, mas para outra URL, configure 'GEREN_CA_BACK_URL' no CMD do front antes de executar 'lein run'

## Menu

1. Consultar dados de uma ação
2. registrar compra
3. registrar venda
4. consultar extrato por período
5. consultar saldo da carteira
0. sair

Para registrar uma operação de compra e venda, informe o **ticker** (informados mais abaixo no documento) , a data no formato **'YYYY-MM-DD'** e a **quantidade inteira de ações**. O preço vem do back-end e da cotação diária da Alpha Vantage. Exemplo de corpo JSON:

    {"ticker":"ITUB4","data":"2026-12-04","quantidade":10}

# geren-ca-back

Back-end do Gerenciador de Carteira de Ações, desenvolvido em Clojure.

## Lógica da carteira

O namespace 'geren-ca-back.carteira' mantém as transações em memória, em um
átomo cujo valor é uma lista de mapas, calcula os valores das transações, filtra extratos por período e calcula a quantdade líquida por ticker.

As transações aceitam datas dos últimos três meses e uma venda é recusada se deixar a quantidade de ações negativa em qualquer data.

## Convenção de nomes no código

Funções, variáveis e parâmetros com nomes compostos usam lower camel case
(por exemplo, `calcularTotal`, `validarTransacao`, `saldoCarteira`,
`cotacaoHistorica` e `chamarApi!`). Os nomes das chaves dos mapas/JSON, das
rotas HTTP, dos namespaces e das variáveis de ambiente permanecem como estão,
pois fazem parte dos contratos da aplicação ou das convenções do Clojure.

## Cotação Alpha Vantage

O namespace 'geren-ca-back.alpha-vantage' consulta 'TIME_SERIES_DAILY' com
'outputsize=compact'. O fechamento da data exata é usado como preço da transação, enquanto finais de semana, feriados ou datas sem cotação não recebem preço de outro dia. O endpoint diário não informa horário intradiário, então ':hora' é retornado como 'nil'.

O símbolo é enviado à Alpha Vantage, exceto pelos tickers B3 de referência, que são convertidos para o formato '*.SAO':

| Instituição | Ticker |
| --- | --- |
| Itaú Unibanco | ITUB4 |
| Bradesco | BBDC4 |
| Banco do Brasil | BBAS3 |
| Santander Brasil | SANB11 |
| BTG Pactual | BPAC11 |
| JPMorgan Chase | JPM |
| Bank of America | BAC |
| Goldman Sachs | GS |

Essa lista é apenas de referência e não limita os tickers aceitos pelo cliente. Dessa forma, os nomes dessas oito instituições são fornecidos localmente. 

## Endpoints da API

Todas as respostas e requisições com corpo usam JSON.

| Método | Endpoint | Uso |
| --- | --- | --- |
| `GET` | `/acao/:ticker` | Cotação diária mais recente disponível |
| `GET` | `/acao/:ticker?data=YYYY-MM-DD` | Cotação diária da data exata |
| `POST` | `/transacoes/compra` | Registrar uma compra |
| `POST` | `/transacoes/venda` | Registrar uma venda |
| `GET` | `/transacoes?inicio=YYYY-MM-DD&fim=YYYY-MM-DD` | Extrato com datas inclusivas |
| `GET` | `/saldo` | Quantidade atual por ticker |

Uma venda que exceda a posição disponível recebe HTTP '422'. Datas inválidas ou
períodos inconsistentes recebem HTTP '400', uma data sem cotação exata recebe
HTTP '404'. As mensagens de erro também são retornadas em JSON.

## Explorando a API pelo navegador

Rotas GET que podem ser abertas nonavegador:

- http://localhost:3000/ : confirmação de que a API está ativa
- http://localhost:3000/acao/ITUB4 : cotação diária mais recente disponível
- http://localhost:3000/acao/ITUB4?data=2026-12-04 : cotação da data exata
- http://localhost:3000/transacoes?inicio=2026-12-04&fim=2026-12-04 : extrato
  desse dia
- http://localhost:3000/saldo : quantidade atual de ações por ticker
