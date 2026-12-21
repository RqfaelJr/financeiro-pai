# Projeção Trienal AFO Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Projeção orçamentária 2027–2029 com premissas gravadas por exercício, parcelas derivadas dos contratos e Simulador de Impacto Trienal na tela.

**Architecture:** Entidade `PremissaProjecao` (uma por exercício) com serviço que devolve os padrões da planilha quando não há registro. `ProjecaoTrienalService` lê a grade do `OrcamentoService` (itens do exercício e `parcelasDerivadas` de cada ano) e projeta. O simulador é uma função pura em JS, sem gravar.

**Tech Stack:** Java 21 / Spring Boot / JPA (`ddl-auto=update`), Testcontainers, JS puro.

**Spec:** `docs/superpowers/specs/2026-12-21-projecao-afo-design.md`

## Global Constraints

- Branch `feat/fase3-projecao-afo` a partir de `main`; merge `--no-ff`.
- Padrões sem premissa gravada: taxaReceitas 0.045, taxaDespesas 0.045, amortizacaoExtraAnual 0.00.
- Validação: taxas > −1; amortização ≥ 0; senão `RegraContabilException` (422).
- Projeção de item: cada ano = ano anterior × (1 + taxa), arredondado a 2 casas HALF_EVEN. Parcelas sem reajuste.
- Titularidade vazia ou CONSOLIDADO = todos (mesma regra do `OrcamentoController`).
- Razões com 4 casas, nulas com divisor zero (`BalancoOrcamentarioService.razao`, mesmo pacote).
- Dados de teste fictícios.

## Review Focus

- Contrato que termina no meio de T+1 (cronograma 18 parcelas desde jan/2027): T+1 com 6 parcelas, T+2 zero — teste na Task 2.
- Contrato em CARENCIA_FUTURA começando em mai/2027: 8 parcelas em T, 12 em T+1 e T+2 — teste na Task 2.
- Exercício sem orçamento nem contratos: tudo zero, comprometimento nulo, sem erro — teste na Task 2.
- Filtro de titular: item COMUM não entra no filtro RAFAEL — teste na Task 2.
- Premissa inválida (taxa −1, amortização negativa) → 422 — teste na Task 1.

---

### Task 1: Premissas da projeção

**Files:**
- Create: `financeiro/src/main/java/junior/rafael/financeiro/domain/orcamento/PremissaProjecao.java`
- Create: `financeiro/src/main/java/junior/rafael/financeiro/repository/PremissaProjecaoRepository.java`
- Create: `financeiro/src/main/java/junior/rafael/financeiro/request/PremissaProjecaoRequest.java`
- Create: `financeiro/src/main/java/junior/rafael/financeiro/response/PremissaProjecaoResponse.java`
- Create: `financeiro/src/main/java/junior/rafael/financeiro/service/ProjecaoTrienalService.java` (só a parte de premissas nesta task)
- Create: `financeiro/src/main/java/junior/rafael/financeiro/controller/ProjecaoController.java`
- Test: `financeiro/src/test/java/junior/rafael/financeiro/orcamento/ProjecaoTrienalTest.java`

**Interfaces:**
- Produces:
  - `@Entity PremissaProjecao` — `Long id`, `int exercicio` (unique), `BigDecimal taxaReceitas` (precision 7, scale 4), `BigDecimal taxaDespesas` (7,4), `BigDecimal amortizacaoExtraAnual` (15,2); Lombok `@Getter @Setter @NoArgsConstructor`.
  - `PremissaProjecaoRepository extends JpaRepository<PremissaProjecao, Long>` com `Optional<PremissaProjecao> findByExercicio(int exercicio)`.
  - `record PremissaProjecaoRequest(BigDecimal taxaReceitas, BigDecimal taxaDespesas, BigDecimal amortizacaoExtraAnual)`
  - `record PremissaProjecaoResponse(int exercicio, BigDecimal taxaReceitas, BigDecimal taxaDespesas, BigDecimal amortizacaoExtraAnual, boolean gravada)`
  - `ProjecaoTrienalService.premissas(int exercicio): PremissaProjecaoResponse` e `salvarPremissas(int exercicio, PremissaProjecaoRequest r): PremissaProjecaoResponse`
  - `GET /api/v1/projecao/premissas?exercicio=` e `PUT /api/v1/projecao/premissas?exercicio=`

- [ ] **Step 1: Branch** — `git checkout -b feat/fase3-projecao-afo`
- [ ] **Step 2: Testes de premissas**

```java
@Test void premissasSemRegistroUsamOsPadroesDaPlanilha() {
    PremissaProjecaoResponse p = projecaoService.premissas(2027);
    // taxaReceitas 0.045, taxaDespesas 0.045, amortizacaoExtraAnual 0, gravada false
}
@Test void salvarPremissasGravaEAtualiza() {
    projecaoService.salvarPremissas(2027, new PremissaProjecaoRequest(new BigDecimal("0.05"), new BigDecimal("0.04"), new BigDecimal("1000.00")));
    projecaoService.salvarPremissas(2027, new PremissaProjecaoRequest(new BigDecimal("0.045"), new BigDecimal("0.045"), new BigDecimal("1000.00")));
    // premissas(2027): 0.045, 0.045, 1000.00, gravada true; só um registro no repositório
}
@Test void premissaInvalidaDa422() throws Exception {
    // PUT /api/v1/projecao/premissas?exercicio=2027 com taxaReceitas -1 → 422; com amortizacaoExtraAnual -1 → 422
    // GET devolve $.gravada false
}
```

- [ ] **Step 3: Rodar e ver falhar** — `cd financeiro && ./mvnw -q test -Dtest=ProjecaoTrienalTest` → erro de compilação.
- [ ] **Step 4: Implementar** entidade, repositório, records, os dois métodos do serviço e o controller.
- [ ] **Step 5: Rodar e ver passar** — mesmo comando, 3 testes verdes.
- [ ] **Step 6: Commit** — `git commit -m "feat: premissas da projeção trienal AFO por exercício"`

### Task 2: Projeção trienal

**Files:**
- Create: `financeiro/src/main/java/junior/rafael/financeiro/response/ProjecaoTrienalResponse.java`
- Modify: `ProjecaoTrienalService.java`, `ProjecaoController.java`
- Test: `ProjecaoTrienalTest.java`

**Interfaces:**
- Consumes: `OrcamentoService.grade(int, Titularidade)` (itens gravados + parcelas do exercício) e `OrcamentoService.parcelasDerivadas(int, Titularidade)` (T+1, T+2); `premissas(int)` (Task 1).
- Produces:
  - `record ProjecaoTrienalResponse(int exercicio, Titularidade titularidade, PremissaProjecaoResponse premissas, List<Integer> anos, List<LinhaProjecao> receitas, LinhaProjecao totalReceitas, List<LinhaProjecao> despesas, LinhaProjecao totalDespesas, List<LinhaProjecao> parcelas, LinhaProjecao totalParcelas, LinhaProjecao amortizacaoExtra, LinhaProjecao totalSaidas, LinhaProjecao resultado, LinhaProjecao necessidadeMensal, LinhaProjecao comprometimento, String diagnostico)`
  - `record LinhaProjecao(String codigoConta, String rubrica, Titularidade titularidade, List<BigDecimal> valores, BigDecimal acumulado)` — `valores` tem 3 posições (T, T+1, T+2).
  - `ProjecaoTrienalService.projetar(int exercicio, Titularidade titularidade): ProjecaoTrienalResponse`
  - `GET /api/v1/projecao/trienal?exercicio=&titularidade=`

Regras: receitas = itens dos grupos `receita()`; despesas = DESPESA_FIXA_SAUDE, APORTE_PREVIDENCIA, GASTO_VARIAVEL; parcelas casadas por `contratoId` entre os três anos (rubrica do primeiro ano em que aparece); `necessidadeMensal` = resultado ÷ 12 (acumulado ÷ 36), 2 casas; `comprometimento` = razão C ÷ A por ano e no acumulado; diagnóstico pelo resultado acumulado.

- [ ] **Step 1: Testes da projeção** — cenário: item 4.1.1.01 RAFAEL "Salário" 9.000,00/mês; item 3.2.1.01 RAFAEL "Pensão" 366,24/mês; item 3.3.1.01 COMUM "Plano" 794,04/mês; contrato CDC (RAFAEL, ATIVO, parcela 1.000,00, 18 parcelas, inicioCarencia 01/01/2027); contrato Renegociação BB (RAFAEL, CARENCIA_FUTURA, parcela 1.390,90, 60 parcelas, inicioCarencia 01/05/2027); premissas 4,5% / 4,5% / 1.000,00.

```java
@Test void projetaReceitasEDespesasPelasTaxasEParcelasPeloCronograma() {
    ProjecaoTrienalResponse p = projecaoService.projetar(2027, Titularidade.RAFAEL);
    // anos [2027, 2028, 2029]
    // receita Salário: 108000.00, 112860.00, 117938.70; acumulado 338798.70
    // despesa Pensão: 4394.88, 4592.65, 4799.32 (Plano COMUM fora do filtro RAFAEL)
    // parcela CDC: 12000.00, 6000.00, 0  (termina em jun/2028)
    // parcela BB: 11127.20, 16690.80, 16690.80 (ano cheio)
    // totalParcelas: 23127.20, 22690.80, 16690.80
    // amortizacaoExtra: 1000.00 nos três anos
    // resultado: 79477.92, 84576.55, 95448.58
    // comprometimento 2027: 0.2141; diagnostico "SUPERÁVIT TRIENAL"
}
@Test void consolidadoIncluiItensComuns() // projetar(2027, null): despesa Plano 9528.48, 9957.26, 10405.34
@Test void exercicioVazioDaZeroSemErro() // projetar(2031, null): totais zero, comprometimento valores nulos, diagnostico "SUPERÁVIT TRIENAL"
@Test void endpointDaProjecao() // GET /api/v1/projecao/trienal?exercicio=2027&titularidade=CONSOLIDADO → 200, $.anos[2] == 2029
```

- [ ] **Step 2: Rodar e ver falhar** — `./mvnw -q test -Dtest=ProjecaoTrienalTest` → compilação.
- [ ] **Step 3: Implementar** `ProjecaoTrienalResponse`, `projetar` e o `@GetMapping("/trienal")`.
- [ ] **Step 4: Rodar e ver passar** — 7 testes verdes.
- [ ] **Step 5: Commit** — `git commit -m "feat: projeção trienal AFO com parcelas pelo cronograma dos contratos"`

### Task 3: Tela Projeção AFO e simulador

**Files:**
- Create: `front/pages/projecao.html` (mesmo esqueleto de `orcamento.html`, scripts `utils.js`, `api.js`, `simulador-afo.js`, `projecao.js`)
- Create: `front/js/simulador-afo.js` — `function simularImpacto(base, entrada)`, pura, sem DOM
- Create: `front/js/projecao.js`
- Modify: `front/js/utils.js` (ROTAS: `{ id: "projecao", titulo: "🧭 Projeção AFO", href: "pages/projecao.html" }` depois de Orçamento)

**Interfaces:**
- `simularImpacto(base: number[3], {despesaMensal, despesaPontual, receitaMensal, mesInicio}) → {receitas: number[3], despesas: number[3], impacto: number[3], novo: number[3], pareceres: string[3], acumulado: {impacto, novo}, parecerGeral: string}` com as fórmulas e textos do spec (seção Simulador). Termina com `if (typeof module !== "undefined") module.exports = { simularImpacto };` para a checagem em node.

- [ ] **Step 1: Checagem do simulador (falha antes de existir)**

```bash
node -e 'const {simularImpacto}=require("./front/js/simulador-afo.js");const r=simularImpacto([100,100,100],{despesaMensal:50,despesaPontual:10,receitaMensal:0,mesInicio:7});const ok=r.despesas.join()==="310,610,610"&&r.novo.join()==="-210,-510,-510"&&r.pareceres[0]==="EXIGE COMPENSAÇÃO"&&r.parecerGeral.startsWith("VETO");console.log(ok?"OK":"FALHOU",JSON.stringify(r));process.exit(ok?0:1)'
```
Expected antes: erro "Cannot find module". Depois: `OK`.

- [ ] **Step 2: Implementar `simulador-afo.js`** e rodar a checagem → `OK`.
- [ ] **Step 3: Implementar a página** — filtros (exercício, padrão 2027; titularidade com CONSOLIDADO), card de premissas (taxas em %, amortização em R$, Salvar → PUT e recarrega), KPIs (resultado de cada ano, acumulado, diagnóstico com selo), matriz I a IV com colunas 2027/2028/2029/Acumulado (comprometimento em %, vermelho acima de 30%), simulador (4 campos, recalcula ao digitar com `simularImpacto` sobre `resultado.valores`).
- [ ] **Step 4: Conferir no app** — `docker compose up -d --build`, abrir `http://127.0.0.1/pages/projecao.html` (Chrome headless via CDP se a extensão seguir desconectada): matriz preenchida, salvar premissa muda os números, simulador reage, console sem erro.
- [ ] **Step 5: Commit** — `git commit -m "feat: tela Projeção AFO com premissas e Simulador de Impacto Trienal"`

### Task 4: Plano e fechamento

- [ ] **Step 1:** Em `docs/plano-implementacao.md`, marcar `[x] **Projeção trienal AFO (2027–2029):**` com os endpoints, as decisões de 21/12/2026 e o link do spec.
- [ ] **Step 2:** Suíte completa — `cd financeiro && ./mvnw -q test` → 0 falhas.
- [ ] **Step 3:** `git add docs && git commit -m "docs: projeção trienal AFO no plano de implementação"`
