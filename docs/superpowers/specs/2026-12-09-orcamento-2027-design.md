# Orçamento 2027 — Design (Fase 2, frente 1)

Fontes: Manual 5.4 item 4 (`ItemOrcamento`, `AlteracaoOrcamentaria`, sem contas das classes 5–8) e 6.a.ii
(grade de 12 meses pelo Plano de Contas); planilha, aba `6_Orcamento_Fluxo_Anual`.

## Por quê

O orçamento é a base da Norma 1 (contrato novo precisa de respaldo orçamentário), da Norma 3 (teto de gastos
variáveis) e do Radar M/M+1/M+2. Os valores reais só existem na planilha; o pacote de carga traz a grade vazia.

## Abordagens

- **A — importar a aba 6 da planilha.** Sem redigitação; repete em 2028.
- **B — digitar na grade.** Menos código, ~40 linhas × 12 meses à mão.
- **C — as duas (escolhida pelo usuário em 09/12/2026).** Importa uma vez; ajustes pela tela viram `AlteracaoOrcamentaria`.

## Decisões

- **Arquivo importado: o .xlsx da planilha inteira** (Arquivo → Fazer download → Microsoft Excel), lido com Apache POI.
  O CSV do Google Sheets sai com vírgula e só da aba aberta; o .xlsx é um clique e o importador acha a aba sozinho.
- **Layout da aba 6 (Manual 5.4, item 6.a.ii, desde 15/12/2026):** A = código da conta analítica (C.G.S.CC), B = nome da
  conta, C = subitem ("—" quando não há), D = nota explicativa, E = titularidade, F:Q = jan–dez. A rubrica do item é o
  subitem ou, sem ele, o nome da conta; a descrição é a nota; a titularidade da coluna E prevalece sobre a da conta.
  Cabeçalho fora desse layout é recusado. Linhas cuja coluna A não é um código analítico (subtotais 4.1, 3.6, 1.2, "—")
  são ignoradas. As seções vêm do título na coluna B:
  1 Receitas, 2 Despesas fixas, 3 Parcelas de dívidas, 4 Gastos variáveis; a seção 5 em diante encerra a leitura.
- **Várias rubricas por conta**: chave do item = (exercício, conta, rubrica).
- **Grupo orçamentário** (pela seção e pela conta): 4.1 → RECEITA_ORDINARIA, 4.2 → RENDA_EXTRA, 4.3 → RECEITA_FINANCEIRA,
  seção 2 classe 3 → DESPESA_FIXA_SAUDE, seção 2 classe 1 (1.2.2.01) → APORTE_PREVIDENCIA, seção 4 → GASTO_VARIAVEL
  (é o que a Norma 3 vai somar).
- **Parcelas de dívida não são importadas nem gravadas**: saem dos contratos ATIVO e CARENCIA_FUTURA
  (ATRASADO_ACORDO e QUITADO fora). Cronograma fixo por contrato: primeira parcela no mês de `inicioCarencia`
  (ou no mês seguinte à contratação, ou jan/2027), total de parcelas = `parcelasAVencer` + parcelas já pagas.
  Pagar parcela não muda o orçamento. A seção 3 da planilha só é comparada com o derivado e as diferenças viram avisos
  na prévia.
- **Conferência de layout**: a soma dos itens de cada seção importada tem de bater com a linha TOTAL da seção na
  planilha, senão 422 e nada é gravado.
- **Titularidade do item**: a sugerida da conta (COMUM se não houver); editável na tela.
- **Alterações**: a primeira importação é a dotação inicial (sem alteração). Depois, cada mês alterado — pela tela ou
  por reimportação — gera uma `AlteracaoOrcamentaria` (valorAnterior, valorNovo, dataVigencia = 1º dia do mês,
  motivo). Motivo obrigatório na tela; na reimportação, "Reimportação da planilha". Item criado pela tela registra
  alterações a partir de zero. Sem exclusão de item: zera-se pela edição (fica no histórico).
- **Prévia**: `simular=true` devolve itens novos, alterados e avisos, sem gravar (mesmo padrão da carga inicial).

## API

- `POST /api/v1/importacao/orcamento?exercicio=2027&simular=` — corpo: bytes do .xlsx.
- `GET /api/v1/orcamento?exercicio=2027&titularidade=` — itens (gravados + parcelas derivadas) e totais mensais por grupo
  e o resultado (receitas − despesas fixas − aporte − parcelas − variáveis).
- `POST /api/v1/orcamento/itens`, `PUT /api/v1/orcamento/itens/{id}` — com `motivo`.
- `GET /api/v1/orcamento/alteracoes?exercicio=2027`.

## Tela

`pages/orcamento.html`: grade por seção com 12 meses e total; filtro de titular; editar item (12 campos,
"replicar mês 1 para os 12 meses", motivo); novo item; importar .xlsx com prévia; histórico de alterações.

## Fora deste pedaço

Norma 1 / Norma 3 / Radar (consomem este orçamento), projeção trienal AFO (Fase 3).
