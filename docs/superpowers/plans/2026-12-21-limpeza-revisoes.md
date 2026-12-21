# Limpeza dos pendentes das revisões — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: superpowers:executing-plans. Steps use checkbox (`- [ ]`) syntax.

**Goal:** Fechar os pontos menores das revisões de DFC, Projeção AFO e Pacote de Auditoria.

**Architecture:** Correções locais em cada área; um utilitário `ParametroTitularidade` no pacote `controller`.

**Tech Stack:** Java 21 / Spring Boot, Testcontainers, JS puro.

**Spec:** `docs/superpowers/specs/2026-12-21-limpeza-revisoes-design.md`

## Global Constraints

- Branch `fix/limpeza-revisoes`; merge `--no-ff`. Cada correção com teste que falha antes (front: checagem em node/headless).
- Códigos 422: `TITULARIDADE_INVALIDA`, `EXERCICIO_INVALIDO` (fora de 2000–2100), `PREMISSA_INVALIDA` (taxa ≥ 10 ou amortização ≥ 10.000.000.000).

## Review Focus

- Captação em passivo sem caixa (compra no cartão) continua fora do previsto × realizado — teste na Task 1.
- Estorno de parcela de cartão volta de 2.2 — teste na Task 2.
- `titularidade=consolidado` (minúsculo) = consolidado — teste na Task 3.

---

### Task 1: Previsto × realizado

**Files:** `service/PrevistoRealizadoService.java`, `response/PrevistoRealizadoLinha.java`, `exportacao/PrevistoRealizadoTest.java`

- `PrevistoRealizadoLinha(codigoConta, tituloConta, mes, previsto, realizado, entradaCapital, desvio)`.
- Crédito em passivo exigível com caixa e crédito em 1.2 com caixa → `entradaCapital` (positivo); PAGAMENTO_PARCELA sem contrato → ignorado.
- [ ] Testes: `captacaoEResgateVaoParaEntradaDeCapital` (fev: D banco / C 2.1.1.01 5.000 e D banco / C 1.2.2.01 300 → 2.1.1.01 fev realizado 0, entradaCapital 5000.00, desvio −previsto; 1.2.2.01 fev entradaCapital 300.00); `consolidadoIncluiTodosOsTitulares` (lançamento MARISA em 4.1.1.02 aparece só no consolidado); `realizadoBateComOBo` (somas por grupo de conta = linhas do BO realizadas no ano: 4.x = 1.1+1.2+1.3; 3.x = 3.1+3.2+3.3; passivos = 4.1+4.2; 1.2 = 4.3; entradaCapital = 2.1+2.2).
- [ ] RED → implementar → GREEN → commit `fix: previsto × realizado separa captação e resgate em entrada de capital`

### Task 2: DFC

**Files:** `service/DemonstracaoFluxosCaixaService.java`, `relatorio/DfcTest.java`, `docs/superpowers/specs/2026-12-21-dfc-design.md`

- Parte do passivo no pagamento de parcela: conta do contrato OPERACIONAL → `2.2` (sinal de saída); FINANCIAMENTO (ou nulo) → divisão 6.1/6.2 como hoje.
- [ ] Testes: `parcelaDeCartaoVaiParaDespesaOperacional` (contrato em 2.1.2.01 OPERACIONAL, parcela 200 sem juros paga no banco em fev → 2.2 = 200, 6.1 = 0); `estornoDeParcelaEmOutroMesSaiDosJurosEDaAmortizacao` (estorno do CDC em 03/02 → fev: 2.3 = −100, 6.1 = −200, 6.2 = −50, conciliado).
- [ ] Corrigir no spec da DFC a frase sobre o CONCILIADO.
- [ ] RED → GREEN → commit `fix: DFC classifica parcela de cartão como operacional`

### Task 3: Parâmetros inválidos

**Files:** Create `controller/ParametroTitularidade.java` (`static Titularidade ler(String)`: vazio/CONSOLIDADO sem diferença de maiúsculas → null; desconhecida → 422); usar em `Exportacao`, `Lancamento`, `Orcamento`, `Projecao`, `Relatorio` controllers. `ProjecaoTrienalService.validarTaxa` com teto; validação de exercício em `ExportacaoController` e `ProjecaoController`. Test: `exception/ParametrosInvalidosTest.java` (MockMvc).
- [ ] Testes: `titularidadeEmMinusculasEhAceita` (`/projecao/trienal?titularidade=rafael` 200; `/exportacao/pacote-auditoria?titularidade=consolidado` 200); `titularidadeDesconhecidaDa422` (`/orcamento?titularidade=X`, `/lancamentos?titularidade=X`, `/exportacao/...?titularidade=X` → 422 `TITULARIDADE_INVALIDA`); `exercicioForaDaFaixaDa422` (`/exportacao/pacote-auditoria?exercicio=0`, `/projecao/trienal?exercicio=99999` → 422 `EXERCICIO_INVALIDO`); `premissaGiganteDa422` (taxa 1000, amortização 1e13 → 422).
- [ ] RED → GREEN → commit `fix: parâmetros inválidos respondem 422 com mensagem`

### Task 4: Pacote de auditoria por dentro

**Files:** `exportacao/PacoteAuditoriaService.java`, `exportacao/TabelaCsv.java`, `controller/ExportacaoController.java`, `exportacao/PacoteAuditoriaTest.java`

- `PacoteAuditoriaService.tabela(String nome, int exercicio, Titularidade t): Optional<TabelaCsv>` monta só a parte pedida (nome desconhecido → vazio → 404); `tabelas(...)` passa a usar o mesmo mapa nome → fornecedor.
- `TabelaCsv`: `setAccessible(true)` no acessor; `celula` lança `IllegalArgumentException` para `Collection` ou `Record`.
- CSV da projeção: colunas `bloco, codigoConta, rubrica, titularidade, a<T>, a<T+1>, a<T+2>, acumulado` (montado sem `LinhaAfo` fixo).
- JSON com `download=true` → `Content-Disposition: attachment; filename="pacote-auditoria-<exercicio>.json"`.
- [ ] Testes: `csvsDeExercicioVazioSaemSoComCabecalho` (2031: 10 tabelas, diario e previsto-realizado só com cabeçalho); `projecaoAfoUsaOsAnosNasColunas` (cabeçalho contém `a2027;a2028;a2029`); `jsonComDownloadVemComoAnexo`; `celulaComListaFalha` (`TabelaCsv.de` com record de lista → `IllegalArgumentException`).
- [ ] RED → GREEN → commit `fix: pacote de auditoria monta só o CSV pedido e nomeia os anos da projeção`

### Task 5: Projeção AFO

**Files:** `service/ProjecaoTrienalService.java`, `orcamento/ProjecaoTrienalTest.java`, `front/js/simulador-afo.js`, `front/js/projecao.js`

- Diagnóstico "SEM ORÇAMENTO" quando receitas e saídas são zero nos três anos; parcelas ordenadas por código da conta e id do contrato.
- Simulador: impacto e novo resultado arredondados a centavos antes de comparar.
- Tela: o campo do mês recebe o valor usado; nota "média mensal no triênio" na linha da necessidade.
- [ ] Testes: `exercicioVazioDaZeroSemErro` passa a esperar "SEM ORÇAMENTO"; `comprometimentoNuloNoJson` (`$.comprometimento.valores[0]` nulo para 2031); `contratoQueComecaDepoisEntraNaOrdemDaConta`; checagem node do simulador (receita 0,10/mês desde jan contra pontual 1,20 → "NEUTRO").
- [ ] RED → GREEN → commit `fix: projeção AFO sem orçamento, ordem das parcelas e simulador em centavos`

### Task 6: Card de exportação

**Files:** `front/pages/importacao.html`
- Links refeitos no `input`; `target="_blank"` em todos; JSON com `download=true`.
- [ ] Checagem headless: digitar ano 2028 sem sair do campo → links com `exercicio=2028`; JSON link contém `download=true`; todos com `target=_blank`.
- [ ] Commit `fix: card de exportação atualiza os links ao digitar e baixa o JSON`

### Task 7: Fechamento

- [ ] Suíte completa → 0 falhas; commit dos docs; revisão final; merge e push.
