# Pacote de Auditoria Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Exportar o exercício num pacote JSON único e em CSVs simples (um por parte, e um ZIP com todos) para conferência e análise externa.

**Architecture:** `PrevistoRealizadoService` (pacote `service`, reaproveita `LancamentoDoPeriodo`) calcula a única regra nova. `PacoteAuditoriaService` (pacote `exportacao`) chama os serviços de relatório existentes e monta o pacote. `TabelaCsv` converte listas de records em linhas por reflexão sobre os componentes do record, e escreve CSV e ZIP.

**Tech Stack:** Java 21 / Spring Boot, Testcontainers, `java.util.zip`, JS puro.

**Spec:** `docs/superpowers/specs/2026-12-21-pacote-auditoria-design.md`

## Global Constraints

- Branch `feat/fase3-pacote-auditoria` a partir de `main`; merge `--no-ff`.
- Período = 01/01 a 31/12 do exercício; BP em 31/12; DRE/BO/BF/DFC com `Periodicidade.ANO`.
- Titularidade vazia ou CONSOLIDADO = consolidado (`null` nos serviços).
- CSV: `;`, UTF-8 com BOM (`﻿`), `\r\n` entre linhas, decimal com vírgula sem milhar (`BigDecimal.toPlainString()` com `.`→`,`), datas ISO, nulo = vazio, aspas quando houver `;`, `"`, `\r` ou `\n` (aspas internas duplicadas).
- Nomes dos CSVs: `validacoes`, `balancete`, `bp`, `dre`, `bo`, `bf`, `dfc`, `diario`, `previsto-realizado`, `projecao-afo`.
- Dados de teste fictícios.

## Review Focus

- Estorno de pagamento de parcela no Previsto × Realizado desconta da conta do contrato — teste na Task 1.
- Juros da parcela não aparecem em 3.6.2 no realizado — teste na Task 1.
- Texto com `;` e aspas no histórico não quebra o CSV — teste na Task 3.
- Arquivo CSV desconhecido → 404, não 500 — teste na Task 3.
- Exercício sem movimento gera pacote com tabelas vazias e validações ok — teste na Task 2.

---

### Task 1: Previsto × Realizado por conta e mês

**Files:**
- Create: `financeiro/src/main/java/junior/rafael/financeiro/response/PrevistoRealizadoLinha.java`
- Create: `financeiro/src/main/java/junior/rafael/financeiro/service/PrevistoRealizadoService.java`
- Test: `financeiro/src/test/java/junior/rafael/financeiro/exportacao/PrevistoRealizadoTest.java`

**Interfaces:**
- Produces:
  - `public record PrevistoRealizadoLinha(String codigoConta, String tituloConta, int mes, BigDecimal previsto, BigDecimal realizado, BigDecimal desvio)`
  - `PrevistoRealizadoService.porContaEMes(int exercicio, Titularidade titular): List<PrevistoRealizadoLinha>` — ordem por código da conta e mês; 12 linhas por conta com algum valor não zero.

Regras: as do spec (seção Previsto × Realizado). Previsto dos itens filtra titular como o BO (`item.getTitularidade() != titular` sai); parcelas via `orcamentoService.parcelasDerivadas(exercicio, titular)` na conta `codigoConta` do item derivado. Realizado: `LancamentoDoPeriodo.agrupar(partidaRepository.doPeriodo(01/01, 31/12, titularidades(titular)))`, pula `foraDoOrcamento()`; `PAGAMENTO_PARCELA` → `totalDebitos() × sinal()` na conta de `contrato()`; demais partidas pelas regras do spec, com `naturezaOriginal` e `sinal`.

- [ ] **Step 1: Branch** — `git checkout -b feat/fase3-pacote-auditoria`
- [ ] **Step 2: Teste** — cenário de janeiro/2027 do `BalancoOrcamentarioFinanceiroTest` (mesmas contas, contratos, itens e lançamentos: folha pela transitória, consignado 150 pago pela transitória, CDC 350 no banco com juros 100, Avalanche 1.000, pensão + duplicado estornado, IOF 12,50, VA 400, patronal 1.086,02 contra PL, deságio Cooperforte 500).

```java
@Test void previstoERealizadoPorContaNoMes() {
    List<PrevistoRealizadoLinha> l = service.porContaEMes(2027, Titularidade.RAFAEL);
    // 4.1.1.01 jan: previsto 9000.00, realizado 9000.00, desvio 0
    // 3.2.1.01 jan: 366.24 / 366.24 (duplicado estornado); fev: 366.24 / 0 / -366.24
    // 3.6.2.01 jan: realizado 12.50 (juros das parcelas fora)
    // 2.1.1.01 jan: previsto 450.00 (CDC 300 + consignado 150), realizado 1500.00 (350 + 150 + 1000), desvio 1050.00
    // 1.2.2.01 jan: previsto 362.90, realizado 362.90 (patronal contra PL fora)
    // nenhuma linha de 3.2.2.01 (VA) nem de 2.1.3.01 (deságio)
    // cada conta presente tem 12 linhas
}
@Test void estornoDoPagamentoDeParcelaDescontaDaContaDoContrato()
    // estornar o pagamento do CDC em 15/01: 2.1.1.01 jan realizado 1150.00
```

- [ ] **Step 3: Rodar e ver falhar** — `cd financeiro && ./mvnw -q test -Dtest=PrevistoRealizadoTest` → compilação.
- [ ] **Step 4: Implementar** record e serviço.
- [ ] **Step 5: Rodar e ver passar** — 2 verdes.
- [ ] **Step 6: Commit** — `git commit -m "feat: previsto × realizado por conta e mês"`

### Task 2: Pacote JSON

**Files:**
- Create: `financeiro/src/main/java/junior/rafael/financeiro/exportacao/PacoteAuditoria.java`
- Create: `financeiro/src/main/java/junior/rafael/financeiro/exportacao/PacoteAuditoriaService.java`
- Create: `financeiro/src/main/java/junior/rafael/financeiro/controller/ExportacaoController.java`
- Test: `financeiro/src/test/java/junior/rafael/financeiro/exportacao/PacoteAuditoriaTest.java`

**Interfaces:**
- Consumes: `RelatorioService.balancete/balancoPatrimonial/dre`, `BalancoOrcamentarioService.bo`, `BalancoFinanceiroService.bf`, `DemonstracaoFluxosCaixaService.dfc`, `ProjecaoTrienalService.projetar`, `PrevistoRealizadoService.porContaEMes` (Task 1), `PartidaRepository.doPeriodo`.
- Produces:
  - `public record PacoteAuditoria(int exercicio, Titularidade titularidade, LocalDateTime geradoEm, LocalDate inicio, LocalDate fim, List<Validacao> validacoes, BalanceteResponse balancete, BalancoPatrimonialResponse bp, DreResponse dre, BoResponse bo, BfResponse bf, DfcResponse dfc, List<LinhaDiario> diario, List<PrevistoRealizadoLinha> previstoRealizado, ProjecaoTrienalResponse projecaoAfo)`
  - `public record Validacao(String relatorio, String indicador, boolean ok)` — 5 linhas: (balancete, "Débitos = Créditos"), (bp, "EQUILIBRADO"), (bo, "BALANCEADO"), (bf, "EQUILIBRADO"), (dfc, "CONCILIADO").
  - `public record LinhaDiario(Long lancamentoId, LocalDate data, String historico, Titularidade titularidade, OrigemLancamento origem, Long estornoDeId, String codigoConta, String tituloConta, Natureza natureza, BigDecimal valor, Long contratoId)`
  - `PacoteAuditoriaService.pacote(int exercicio, Titularidade titular): PacoteAuditoria` (`@Transactional(readOnly = true)`)
  - `GET /api/v1/exportacao/pacote-auditoria?exercicio=&titularidade=`

- [ ] **Step 1: Testes**

```java
@Test void pacoteReuneOsDemonstrativosComAsValidacoes() {
    // cenário: banco 1.1.1.01 com abertura 1000 (RAFAEL), salário 4.1.1.01 e pensão 3.2.1.01; lançamentos de jan:
    // D banco / C salário 5000; D pensão / C banco 366.24 ("Pensão; Ana \"regular\"")
    PacoteAuditoria p = service.pacote(2027, null);
    // inicio 2027-01-01, fim 2027-12-31; validacoes: 5 linhas, todas ok
    // bp.data 2027-12-31; bo/bf/dfc/dre periodicidade "ANO"
    // diario: 6 linhas (abertura 2 + 2 + 2), primeira com data 2027-01-01 e origem ABERTURA
    // previstoRealizado não vazio; projecaoAfo.anos [2027, 2028, 2029]
}
@Test void exercicioSemMovimentoGeraPacoteVazioEValido() // pacote(2031, null): diario vazio, previstoRealizado vazio, validacoes todas ok
@Test void endpointDoPacote() // GET ...?exercicio=2027&titularidade=CONSOLIDADO → 200, $.validacoes.length() == 5, $.bp.equilibrado true
```

- [ ] **Step 2: Rodar e ver falhar** — `./mvnw -q test -Dtest=PacoteAuditoriaTest` → compilação.
- [ ] **Step 3: Implementar** records, serviço e `@GetMapping("/pacote-auditoria")` em `ExportacaoController` (`@RequestMapping("/api/v1/exportacao")`, titularidade como em `ProjecaoController`).
- [ ] **Step 4: Rodar e ver passar** — 3 verdes.
- [ ] **Step 5: Commit** — `git commit -m "feat: pacote de auditoria em JSON"`

### Task 3: CSVs e ZIP

**Files:**
- Create: `financeiro/src/main/java/junior/rafael/financeiro/exportacao/TabelaCsv.java`
- Modify: `PacoteAuditoriaService.java`, `ExportacaoController.java`
- Test: `PacoteAuditoriaTest.java`

**Interfaces:**
- Produces:
  - `record TabelaCsv(String nome, List<String> colunas, List<List<Object>> linhas)` com `static TabelaCsv de(String nome, List<? extends Record> registros)` (colunas = componentes do record) e `static TabelaCsv deQuadros(String nome, Map<String, List<? extends Record>> quadros)` (primeira coluna `quadro`; demais = união dos componentes na ordem em que aparecem; ausente = vazio); `String csv()` (formato das Global Constraints, BOM incluído).
  - `PacoteAuditoriaService.tabelas(PacoteAuditoria p): List<TabelaCsv>` — os 10 arquivos na ordem das Global Constraints. Demonstrativos: BP com quadros Ativo, Passivo Circulante, Passivo Não Circulante, Patrimônio Líquido e uma linha Totais; BO com Receitas, Total Receitas (total, déficit, total geral), Despesas, Total Despesas; BF com Ingressos, Total Ingressos, Dispêndios, Total Dispêndios; DFC com Operacional, Investimento, Financiamento, Outros, Conciliação; DRE com Linhas. Projeção AFO: uma linha por `LinhaProjecao` com coluna `bloco` e T, T1, T2 achatados (colunas `bloco, codigoConta, rubrica, titularidade, t, t1, t2, acumulado`).
  - `byte[] zip(List<TabelaCsv>)` — entradas `<nome>.csv`.
  - `GET /api/v1/exportacao/pacote-auditoria/{arquivo}.csv` (`text/csv; charset=UTF-8`, `Content-Disposition: attachment; filename="<arquivo>-<exercicio>.csv"`; nome desconhecido → `ResponseStatusException(NOT_FOUND)`); `GET /api/v1/exportacao/pacote-auditoria.zip` (`application/zip`, `pacote-auditoria-<exercicio>.zip`).

- [ ] **Step 1: Testes**

```java
@Test void csvUsaPontoEVirgulaVirgulaDecimalEAspas() {
    // tabelas(pacote(2027,null)) → "diario": csv() começa com "﻿" e o cabeçalho
    // "lancamentoId;data;historico;titularidade;origem;estornoDeId;codigoConta;tituloConta;natureza;valor;contratoId"
    // contém "\"Pensão; Ana \"\"regular\"\"\"" e ";366,24;" ; data "2027-01-"
    // "balancete": cabeçalho "codigo;titulo;tipo;nivel;saldoAnterior;debitos;creditos;saldoFinal"
    // nomes das 10 tabelas na ordem das Global Constraints
}
@Test void endpointsCsvEZip() throws Exception {
    // GET .../pacote-auditoria/bo.csv?exercicio=2027 → 200, content-type text/csv, header Content-Disposition contém "bo-2027.csv"
    // GET .../pacote-auditoria/inexistente.csv?exercicio=2027 → 404
    // GET .../pacote-auditoria.zip?exercicio=2027 → 200; ZipInputStream lista 10 entradas, a primeira "validacoes.csv"
}
```

- [ ] **Step 2: Rodar e ver falhar.**
- [ ] **Step 3: Implementar** `TabelaCsv`, `tabelas`, `zip` e os dois endpoints.
- [ ] **Step 4: Rodar e ver passar** — `./mvnw -q test -Dtest=PacoteAuditoriaTest,PrevistoRealizadoTest` → 7 verdes.
- [ ] **Step 5: Commit** — `git commit -m "feat: pacote de auditoria em CSVs e ZIP"`

### Task 4: Card Exportação na tela

**Files:**
- Modify: `front/pages/importacao.html` (script inline já existente) — card "Exportação" com exercício (2027), titularidade (com CONSOLIDADO) e links: Baixar JSON, Baixar ZIP e um por CSV, montados como `API_BASE_URL + "/exportacao/pacote-auditoria…"` com os parâmetros.
- Modify: `front/js/utils.js` — rota `importacao` com título "🔄 Importação / Exportação".

- [ ] **Step 1: Implementar** o card; links mudam ao trocar exercício ou titularidade.
- [ ] **Step 2: Conferir** — `docker compose up -d --build`; Chrome headless em `http://127.0.0.1/pages/importacao.html`: card presente, 12 links, console sem erro; `curl -s -o /dev/null -w "%{http_code}"` em cada link → 200.
- [ ] **Step 3: Commit** — `git commit -m "feat: exportação do pacote de auditoria na tela de Importação / Exportação"`

### Task 5: Plano e fechamento

- [ ] **Step 1:** Em `docs/plano-implementacao.md`, marcar `[x] **Exportação:**` com os endpoints, as decisões de 21/12/2026 e o link do spec.
- [ ] **Step 2:** Suíte completa — `cd financeiro && ./mvnw -q test` → 0 falhas.
- [ ] **Step 3:** `git add docs && git commit -m "docs: pacote de auditoria no plano de implementação"`
