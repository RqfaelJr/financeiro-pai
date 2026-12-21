# Plano de Implementação — Sistema Contábil Familiar

As decisões de arquitetura que fundamentam este plano estão no documento
[Sistema Contábil Familiar — Decisões de Arquitetura](https://claude.ai/artifact/4NEuWKi7bMmYWh5iwA2bHC).

Fontes de verdade do negócio:
- [Manual do Sistema de Controle Pessoal](https://docs.google.com/document/d/1PwKPTsgCqdQiV6ReMyWspV3PgZPPt8I8aHKVqIhKP4I/edit) (Google Docs) — regras, Seção 5.4 e Anexo I.
- [Painel de Controle — Sistema de Controle Pessoal](https://docs.google.com/spreadsheets/d/1-Sdnxwul2ATJW7cyn6rt4e7nMGQbOcKubOOoiVyPGRM/edit) (Google Sheets) — inventário de dívidas, orçamento 2027, projeção AFO e demonstrativos. Comparativo com o sistema em [comparativo-planilha.md](comparativo-planilha.md).

- **Fase 1** — até 31/12/2026: operação mínima para a carga de 01/01/2027.
- **Fase 2** — janeiro/2027: acompanhamento operacional, pronto para o 1º Rito Mensal (~31/01/2027).
- **Fase 3** — fevereiro/2027 em diante: fechamento contábil e auditoria.

---

## Fase 1 — 01/12 a 31/12/2026

Conferida em 21/12/2026: cada item tem código e teste correspondentes (suíte com 181 testes passando) e o ensaio geral da Task 8 rodou duas vezes do zero com saída idêntica.

A Fase 1 entrega a carga inicial, a escrituração diária, os contratos com Avalanche e os três
relatórios que conferem a abertura. Cada tarefa só termina com os testes passando.

| # | Tarefa | Janela | Depende de |
|---|---|---|---|
| 1 | Infraestrutura e base de testes | 01–02/12 | — |
| 2 | Núcleo contábil: Conta, Lancamento, Partida | 03–09/12 | 1 |
| 3 | Hierarquia e ciclo de vida das contas | 10–11/12 | 2 |
| 4 | Contratos de passivo e Avalanche | 12–16/12 | 2 |
| 5 | Importador da carga inicial | 17–21/12 | 3, 4 |
| 6 | Balancete, Razão e BP | 22–26/12 | 2 |
| 7 | Telas do frontend | 22–29/12 | 3–6 |
| 8 | Ensaio geral da carga | 30–31/12 | 5–7 |

### Task 1: Infraestrutura e base de testes

- [x] `docker-compose.yml`: portas como `127.0.0.1:8080:8080`, `127.0.0.1:80:80`, `127.0.0.1:5433:5432`; senha do Postgres lida de `.env`; `.env` no `.gitignore`
- [x] `SecurityConfig`: CORS só para `http://localhost` e `http://127.0.0.1` (aceita também qualquer porta desses dois hosts)
- [x] `pom.xml`: `testcontainers` (`postgresql`, `junit-jupiter`) e `spring-boot-testcontainers` em escopo de teste
- [x] Classe base de teste de integração com `@SpringBootTest` + `@ServiceConnection PostgreSQLContainer("postgres:15-alpine")`
- [x] `@RestControllerAdvice`: `RegraContabilException` → 422 com `{codigo, mensagem}`; entidade não encontrada → 404
- [x] Apagar o volume `postgres_data` (banco zerado) — passo único do início; o banco atual já está no modelo novo

**Pronto quando:** `mvn test` sobe o container e passa; o front só abre em localhost.

### Task 2: Núcleo contábil

Testes escritos primeiro, em `LancamentoServiceTest`:

- [x] Rejeita Σ D ≠ Σ C (422)
- [x] Rejeita partida com valor ≤ 0
- [x] Rejeita partida em conta sintética ou inativa
- [x] Rejeita lançamento sem pelo menos 1 D e 1 C
- [x] Aceita lançamento composto da folha: D 1.1.1.01 5.220,00 + D 1.2.2.01 362,90 + D 3.3.1.01 794,04 / C 4.1.1.01 6.376,94
- [x] Rejeita `idExterno` repetido

Implementação:

- [x] Entidades `Conta`, `Lancamento`, `Partida` e enums (`Natureza`, `TipoConta`, `ClassificacaoDfc`, `Regime`, `StatusConta`, `Titularidade`, `OrigemLancamento`) no pacote `domain`
- [x] Constraints nas entidades: `codigo` e `idExterno` com `@Column(unique = true)`; `@Check` em `valor > 0` e natureza D/C (D/C garantido pelo enum, coberto por `RestricoesDoBancoTest`)
- [x] `ContaRepository`, `LancamentoRepository`; consulta de saldo por conta: `SUM(valor)` agrupado por conta e natureza, com filtros de período e titularidade
- [x] `LancamentoService.criar/editar/excluir` com as validações; `@Transactional`
- [x] `LancamentoController`: `GET/POST /api/v1/lancamentos`, `PUT/DELETE /api/v1/lancamentos/{id}`
- [x] Remover `Base`, `Ativo`, `Passivo`, `Receita`, `Despesa`, `PatrimonioLiquido`, seus enums, repositories, requests, responses, controllers, `PatrimonioLiquidoInitializer`, `VerificaIncosistenciaService`, `VerificaDisponibilidadeEmDeletar` e os services de relatório antigos

**Pronto quando:** os 6 testes passam e o projeto compila sem nenhuma referência a `Base`.

### Task 3: Hierarquia e ciclo de vida das contas

- [x] Teste: criar 1.1.1.01 gera 1, 1.1 e 1.1.1 como sintéticas, com os títulos de classe e grupo do Anexo I
- [x] Teste: conta com partidas não é excluída (422) e pode ser inativada; conta inativa some da lista de contas lançáveis
- [x] Teste: saldo de sintética = soma das analíticas filhas
- [x] `ContaService`: criar, editar (título, DFC, regime, sugestão de titularidade), inativar, excluir
- [x] Mapa fixo de títulos das sintéticas (classes 1–4 e seus grupos do Anexo I A1.1)
- [x] `ContaController`: `GET/POST /api/v1/contas`, `PUT/DELETE /api/v1/contas/{id}`, `POST /api/v1/contas/{id}/inativar`

### Task 4: Contratos de passivo e Avalanche

- [x] Teste: saldo atual = inicial + créditos vinculados − débitos vinculados
- [x] Teste: pagar parcela com saldo 10.000,00, taxa 6,81% a.m., parcela 1.000,00 → juros 681,00 e amortização 319,00
- [x] Teste: ranking Avalanche ordena ATIVO por taxa decrescente; CARENCIA_FUTURA conta como ATIVO a partir de `inicioCarencia`; ATRASADO_ACORDO em bloco separado
- [x] Teste: ajuste de deságio gera D passivo / C 4.3.2.01 e reduz o saldo do contrato
- [x] Teste: `PUT` no contrato não altera `saldoDevedorInicial`
- [x] Teste (Norma 1): contrato criado com data após 01/01/2027 sem justificativa → 422 (enquanto o orçamento não existir, toda criação pós-carga exige justificativa)
- [x] Entidade `ContratoPassivo`, `ContratoService`, `ContratoController`: `GET/POST /api/v1/contratos`, `GET /api/v1/contratos/avalanche`, `POST /api/v1/contratos/{id}/pagamentos`, `POST /api/v1/contratos/{id}/ajustes`
- [x] Valores de pagamento sugeridos e editáveis: o endpoint aceita juros e amortização informados

### Task 5: Importador da carga inicial

- [x] Exportar do protótipo o "Pacote Carga Inicial Completo (JSON)" e guardá-lo em `src/test/resources` como fixture
- [x] Teste: importar a fixture cria as analíticas, as sintéticas, um lançamento de abertura por titular e os contratos
- [x] Teste: BP de abertura fecha (Ativo = Passivo + PL) em cada titular e no consolidado
- [x] Teste: importar duas vezes não duplica nada (`idExterno` e código de conta)
- [x] Teste: soma dos saldos iniciais dos contratos de uma conta diferente do saldo de abertura da conta → 422 e nada gravado
- [x] Teste: lançamento com `"1.1.1.01 - Banco do Brasil — Conta Corrente"` é lido pelo código antes de `" - "`
- [x] `ImportacaoService`: ignora `orcamentoAnual2027`, `projecaoTrienalAFO`, `dataCaixa`, `tipo` e `dentroDoPlano`; classes 5 a 8 ignoradas; tudo numa transação
- [x] `POST /api/v1/importacao/pacote-carga-inicial?simular=true` devolve a prévia (contas, aberturas, contratos com conta sugerida) sem gravar; sem `simular`, recebe a prévia revisada e grava
- [x] Edição de saldo inicial de conta regrava o lançamento de abertura do titular

### Task 6: Balancete, Razão e BP

- [x] Teste: Balancete com Σ débitos = Σ créditos; saldo anterior, débitos, créditos e saldo final por conta, com sintéticas somando filhas
- [x] Teste: Razão de uma conta com saldo inicial do período calculado desde o primeiro lançamento (sem data fixa)
- [x] Teste: BP em uma data, com o resultado do exercício (classes 3 e 4) dentro do PL
- [x] Teste: cada filtro (RAFAEL, MARISA, COMUM, CONSOLIDADO) fecha sozinho e a soma dos três titulares = consolidado
- [x] `RelatorioController`: `GET /api/v1/relatorios/{balancete|razao|bp}?titularidade=&inicio=&fim=&conta=`

### Task 7: Telas do frontend

- [x] Copiar do protótipo as variáveis CSS, cards, tabelas e modais para `front/css`
- [x] `api.js` apontando para `/api/v1`; tratamento de 422 mostrando a mensagem
- [x] Cadastros: árvore do plano de contas (criar, editar, inativar, excluir, saldo inicial) e contratos com ranking Avalanche, Pagar parcela e Ajuste/Acordo
- [x] Lançamentos: modal composto (N linhas D/C, total D e C ao vivo, salvar só habilitado quando iguais), titularidade sugerida pela conta, lista simples por período
- [x] Importação: upload do JSON, prévia com contratos editáveis, confirmar
- [x] Relatórios: Balancete, Razão e BP com filtros de titularidade e período
- [x] Painel principal: menu Cadastros, Lançamentos, Relatórios, Importação

### Task 8: Ensaio geral

- [x] Zerar o banco, subir via `docker compose`, importar o pacote do protótipo — ensaio de 21/12/2026 num projeto Docker separado (`-p ensaio`, volume próprio), sem tocar no banco de uso; pacote `carga/pacote-carga-inicial-2027.json` (41 contas, 12 contratos) + orçamento da aba 6 da planilha (35 itens)
- [x] Conferir o BP de abertura: Previdência 1.2.2.01 R$ 377.720,93; Biz 1.2.1.01 R$ 14.380,00; passivo exigível total R$ 334.841,18 — conferidos Previdência e Biz; o passivo do modelo atual é R$ 333.929,29 (inventário refeito pela planilha em 10/12/2026 e saldo fictício do Consignado Marisa, ver `carga/LEIA-ME.md`); BP fecha nas quatro visões
- [x] Lançar a folha de janeiro (composta) e um pagamento de parcela; conferir Balancete e Razão — Σ D = Σ C = R$ 423.070,11; Razão 1.1.1.01 fecha em R$ 6.421,54 e 1.1.3.01 em R$ 0,00; selos de BP, BO, BF e DFC ok nas quatro visões; fechar e reabrir janeiro ok
- [x] Repetir o processo do zero para garantir que é reproduzível — duas rodadas do zero com saída idêntica

**Pronto quando:** em 01/01/2027 o banco está carregado e o BP de abertura fecha em todas as visões.

---

## Fase 2 — janeiro/2027

- [x] **Orçamento 2027:** `ItemOrcamento` e `AlteracaoOrcamentaria`; tela com grade de 12 meses por conta e titular; botão "replicar mês 1 para os 12 meses"; linhas PARCELA_DIVIDA calculadas dos contratos ATIVO e CARENCIA_FUTURA (ATRASADO_ACORDO fora); testes do "ano cheio" da Renegociação BB (R$ 1.390,90 a partir de mai/2027) e do fim do Consignado Marisa em dez/2027. Importação do .xlsx da planilha (aba 6). Design: [2026-12-09-orcamento-2027-design.md](superpowers/specs/2026-12-09-orcamento-2027-design.md)
- [x] **Fechamento mensal:** `PeriodoFechado`; botão Fechar mês na tela de Relatórios; bloqueio de edição e exclusão em mês fechado; estorno (`POST /api/v1/lancamentos/{id}/estorno`); reabertura com justificativa. Decisões: meses fecham em ordem desde jan/2027 e reabrem do último para trás; fechar exige 1.1.3.01 zerada no fim do mês; mês fechado também bloqueia lançamento novo (inclusive abertura e pagamento de parcela); estorno e lançamento estornado ficam imutáveis; estornar ou excluir pagamento de parcela devolve a parcela ao contrato
- [x] **Norma 3:** endpoint de consumo do teto VARIAVEL do mês; aviso amarelo em 80% e vermelho em 100% no modal de lançamento, sem bloquear. Decisões (09/12/2026): contas próprias para gastos variáveis (`Conta.gastoVariavel`; 3.2.2.03, 3.3.2.01, 3.4.2.01, 3.6.1.03 no pacote, códigos do Anexo I revisado em 10/12/2026); teto do mês = rubricas do orçamento nessas contas (tela ou seção 4 da planilha); semana = ¼ do teto, blocos de 7 dias a partir do dia 1 (a última vai até o fim do mês); `GET /api/v1/orcamento/teto-variavel?data=`
- [x] **Norma 1:** contrato após a carga sem justificativa só se for compra no cartão (2.1.2.x) cuja parcela caiba na margem do teto variável do mês; empréstimo novo sempre exige justificativa
- [x] **Filtros da lista de lançamentos:** período, titularidade, conta (débito ou crédito) e busca textual no histórico. `GET /api/v1/lancamentos?inicio=&fim=&titularidade=&contaId=&lado=D|C&texto=`; conta sintética inclui as filhas; a busca exige todas as palavras, sem diferença de maiúsculas e acentos
- [x] **Radar M/M+1/M+2 no painel principal:** saldo do caixa livre 1.1.1.x sem VA; mês M = max(previsto, realizado) por item; M+1 e M+2 = previsto; semáforo verde/amarelo/vermelho pelo acumulado; corte sugerido = |déficit| ÷ 3; botão Receita Ideal; alerta separado com o total ATRASADO_ACORDO; simulador no front, sem gravar Decisões (09/12/2026): caixa livre = 1.1.1.x no início de M (com a abertura); M por conta e por contrato; despesas pagas com VA fora; amarelo abaixo de um mês de parcelas (o maior dos 3 meses); Receita Ideal = receita média prevista + corte; `GET /api/v1/painel/radar?data=`
- [x] **DRE:** VPD e VPA com numeração hierárquica (1.1, 1.2, 2.1…), filtros de titularidade e periodicidade (mês, trimestre, ano). `GET /api/v1/relatorios/dre?periodicidade=MES|TRIMESTRE|ANO&ano=&periodo=&titularidade=`; referência do grupo segue o código contábil (4.2 → 1.2, 3.3 → 2.3); colunas período e acumulado no ano; o resultado anual bate com o resultado do exercício do BP

## Fase 3 — fevereiro/2027 em diante

- [x] **BO:** receitas previstas × realizadas e despesas fixadas × realizadas, com indicador BALANCEADO. `GET /api/v1/relatorios/bo?periodicidade=&ano=&periodo=&titularidade=`; Quadros I a III da aba BO da planilha; previsão inicial = grade sem as alterações orçamentárias. Decisões (16/12/2026): receita da folha = bruto; parcela cheia (juros + amortização) na 4.1, excedente na 4.2; aporte de previdência na 4.3; VA, abertura e ajustes de contrato fora; empenhada = liquidada = paga. Design: [2026-12-16-bo-bf-design.md](superpowers/specs/2026-12-16-bo-bf-design.md)
- [x] **BF:** ingressos × dispêndios e variação do caixa, com indicador EQUILIBRADO. `GET /api/v1/relatorios/bf?…`; caixa = 1.1.1.x; efeito de cada lançamento rateado pelas contrapartidas; colunas período atual e anterior
- [x] **DFC:** movimentos das contas 1.1.1.x classificados pela DFC da contrapartida (operacional, investimento, financiamento), conciliados com o BF (CONCILIADO). `GET /api/v1/relatorios/dfc?periodicidade=&ano=&periodo=&titularidade=`; Quadros I a V da aba DFC da planilha; mesmo rateio do BF (componente comum). Decisões (21/12/2026): juros da parcela em Operacional 2.3 e só a amortização em Financiamento 6.1 (nota de rodapé na tela); líquido da folha via 1.1.3.01 em Operacional 1.1; contrapartida "Não se aplica" (ex.: PL) em Outros Fluxos Não Classificados. Design: [2026-12-21-dfc-design.md](superpowers/specs/2026-12-21-dfc-design.md)
- [x] **Projeção trienal AFO (2027–2029):** taxas de reajuste configuráveis; parcelas derivadas dos contratos; Simulador de Impacto Trienal para novos projetos. `GET/PUT /api/v1/projecao/premissas?exercicio=`, `GET /api/v1/projecao/trienal?exercicio=&titularidade=`; tela Projeção AFO no menu. Decisões (21/12/2026): premissas gravadas por exercício (padrão 4,5% / 4,5% / R$ 0); receitas e despesas = total do orçamento de T reajustado ano a ano; parcelas pelo cronograma de cada contrato, sem reajuste (ano cheio e fim do contrato); simulador só na tela, com as fórmulas da aba 7. Design: [2026-12-21-projecao-afo-design.md](superpowers/specs/2026-12-21-projecao-afo-design.md)
- [x] **Exportação:** `GET /api/v1/exportacao/pacote-auditoria?exercicio=2027` em JSON e CSVs individuais (Balancete, BP, BO, BF, DFC, Razão, Previsto × Realizado). Também `.../pacote-auditoria/{arquivo}.csv` e `.../pacote-auditoria.zip`; card na tela Importação / Exportação. Decisões (21/12/2026): tabelas simples para análise externa (não o layout da planilha); exercício inteiro, BP em 31/12; inclui DRE, validações e projeção AFO; diário com uma linha por partida; previsto × realizado por conta e mês com as regras do BO; CSV com ";", UTF-8 com BOM, vírgula decimal e datas ISO. Design: [2026-12-21-pacote-auditoria-design.md](superpowers/specs/2026-12-21-pacote-auditoria-design.md)
- [x] **Importações adicionais:** CSVs individuais (separador `;`) e layout de 10 colunas da aba Realizado. `POST /api/v1/importacao/{plano-contas|inventario-passivos|lancamentos|realizado}?simular=` (commit f65cc2e); conta do Realizado pelo de-para Categoria + Tipo; valores "1.234,56" e datas "dd/mm/aaaa" aceitos; idempotente por idExterno. Conferido em 21/12/2026: cabeçalho igual ao da aba Realizado da planilha (v1.7); inicioCarencia do inventário passou a aceitar MM/AAAA e DD/MM/AAAA (antes dava erro 500)
- [ ] **Orçamento 2028:** carga no encerramento de 2027
