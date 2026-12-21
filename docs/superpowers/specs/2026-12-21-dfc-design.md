# DFC — Desenho (Fase 3)

Fontes: Manual, Seção 2.2.1 (DFC), 5.4 (BF e DFC apurados pelas partidas em 1.1.1.x, classificados pelo
`classificacaoDfc` da contrapartida; numeração hierárquica; periodicidade), Anexo I (coluna Classificação DFC) e a aba
`DFC_Fluxos_Caixa` da planilha (versão 1.7, 15/12/2026), cuja estrutura de linhas o sistema espelha.

## Para que serve

Segregar as entradas e saídas do caixa (1.1.1.x) por atividade — Operacional, Investimento e Financiamento — e
conferir no rito de fechamento mensal que o saldo final da DFC bate com o do BF (CONCILIADO ✓).

## Abordagens

- **Componente comum de movimentos de caixa (escolhida):** extrair do `BalancoFinanceiroService` o cálculo do efeito
  de cada lançamento no caixa e o rateio pelas contrapartidas; BF e DFC classificam as mesmas partes. Como toda
  parte cai em alguma linha (Outros é a sobra), o CONCILIADO não confere a classificação: confere as consultas de saldo
  (início, fim, titularidade, abertura) contra a soma dos movimentos (corrigido em 21/12/2026).
- DFC com cálculo próprio: duplicaria o rateio e as regras de estorno; uma divergência entre as cópias apareceria
  como falsa divergência contábil.
- DFC derivada das linhas do BF: impossível separar juros e amortização da parcela (o BF a trata cheia).

## Decisões (21/12/2026)

- **Juros da parcela separados:** no pagamento de parcela, a partida de juros (3.6.2.01) vai para Operacional 2.3 e a
  amortização para Financiamento 6.1 — diferente do BO/BF, que levam a parcela cheia para amortização. Rodapé da tela:
  "Nota: Juros (Operacional 2.3) e amortização (Financiamento 6.1) aparecem separado na DFC; somados, correspondem a
  parcela cheia do BO/BF."
- **Parcela de compra no cartão** (contrato em conta 2.1.2.x, OPERACIONAL): a parte do passivo vai para 2.2, como a
  fatura comum; só contratos em contas FINANCIAMENTO dividem a amortização em 6.1/6.2 (21/12/2026).
- **Folha:** o líquido creditado no caixa contra a transitória 1.1.3.01 ("Não se aplica") entra em Operacional 1.1.
- **Contrapartida "Não se aplica"** (ex.: PL 2.3.x) vai para uma linha **Outros Fluxos Não Classificados**, que entra
  na variação do caixa, para a conciliação não esconder nada. A planilha não tem essa linha.
- Abertura fora (como no BF); estorno segue a origem do estornado; VA fora (o caixa é só 1.1.1.x).

## `GET /api/v1/relatorios/dfc?periodicidade=MES|TRIMESTRE|ANO&ano=&periodo=&titularidade=`

Colunas: período atual e anterior (mesma regra do BF). Atividade = `classificacaoDfc` da conta de contrapartida
(1.1.3.x tratada como OPERACIONAL); linha dentro da atividade = código da conta e sentido original do caixa. Valor
entra positivo quando o caixa anda no sentido da linha (devolução creditada em despesa reduz a linha de desembolso).

| Quadro | Linha | Contrapartida |
|---|---|---|
| I Operacional — 1. Ingressos | 1.1 Remuneração do Trabalho / Proventos Líquidos | 4.1.x ou 1.1.3.x |
| | 1.2 Receitas Patrimoniais / Rendimentos | 4.3.x |
| | 1.3 Outras Receitas Operacionais / Renda Extra | demais OPERACIONAL na entrada |
| I Operacional — 2. Desembolsos | 2.1 Pensões Alimentícias | 3.2.1.x |
| | 2.2 Despesas Operacionais, Utilidades & Gás | demais OPERACIONAL na saída (inclui fatura de cartão 2.1.2.x) |
| | 2.3 Juros e Encargos da Dívida | 3.6.2.x, inclusive os juros da parcela |
| II Investimento | 3.1 Alienação de Bens / Resgates | INVESTIMENTO na entrada |
| | 4.1 Aquisição de Bens / Investimentos e Reserva | INVESTIMENTO na saída |
| III Financiamento | 5.1 Operações de Crédito | FINANCIAMENTO na entrada |
| | 6.1 Amortização — Parcelas Contratuais | amortização do pagamento de parcela, até (parcela do contrato − juros) |
| | 6.2 Amortização — Extraordinária (Avalanche) | excedente da amortização e demais FINANCIAMENTO na saída |
| Outros | Outros Fluxos Não Classificados | NAO_SE_APLICA (exceto 1.1.3.x); sem contrapartida |

Fluxos líquidos: A = 1 − 2, B = 3 − 4, C = 5 − 6, Outros (entradas − saídas).

Quadro IV — Conciliação: variação líquida (A + B + C + Outros); saldo inicial (= saldo IV do BF: 1.1.1.x no início,
abertura incluída); saldo final da DFC (inicial + variação); saldo final do BF (1.1.1.x pela soma das partidas até o
fim); diferença. **CONCILIADO** quando a diferença é zero no período atual e no anterior.

Quadro V — Indicadores: geração operacional (A); margem de caixa operacional (A ÷ 1); cobertura do serviço da dívida
(A ÷ 6); consumo de caixa pelo financiamento (6 ÷ 1). Razões nulas quando o divisor é zero (como no BO/BF).

## Tela

Aba **DFC** em Relatórios, com os filtros de periodicidade do BO/BF, Quadros I a V, selo CONCILIADO / DIVERGÊNCIA e a
nota de rodapé acima.

## Testes

Pagamento de parcela separado em 2.3 e 6.1 (e excedente em 6.2); folha via 1.1.3.01 em 1.1; fatura de cartão em 2.2;
contrapartida no PL em Outros; CONCILIADO por titular e consolidado, período atual e anterior; testes do BF sem mudança
depois da extração do componente comum.

## Fica a critério de quem implementa

Nome e forma do componente comum; títulos exatos das linhas (seguir a planilha); se o front vai em `bobf.js` ou em
arquivo próprio.
