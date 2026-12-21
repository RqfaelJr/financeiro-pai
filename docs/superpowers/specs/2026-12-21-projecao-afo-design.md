# Projeção Trienal AFO — Desenho (Fase 3)

Fontes: Manual, Seção 2.1.2 (impacto trienal T, T+1, T+2), 4.1.1 (simulação na triagem de projetos), 5.4 item 4
(projeção plurianual com taxas configuráveis, "ano cheio" das parcelas e Simulador de Impacto Trienal) e a aba
`7_Projecao_Plurianual_AFO` da planilha (versão 1.7, 15/12/2026).

## Para que serve

Avaliar no Rito Mensal e antes de qualquer compromisso novo se o orçamento do exercício e dos dois seguintes se
sustenta, sem a surpresa de parcelas que começam no meio do ano e pesam 12 meses depois (Renegociação BB a partir de
mai/2027), e testar o impacto de um projeto ou despesa continuada antes de aprová-lo.

## Abordagens

- **Premissas gravadas por exercício, projeção calculada, simulador na tela (escolhida em 21/12/2026):** a projeção
  oficial é a mesma em todo rito e pode ir ao pacote de auditoria; simular não altera nada (Manual, Frente 2).
- Premissas só na tela: mais simples, mas o número "oficial" muda a cada abertura.
- Projeção gravada (snapshot): duplicaria o orçamento e envelheceria com cada alteração orçamentária.

## Decisões (21/12/2026)

- **Premissas** por exercício-base: taxa de reajuste das receitas, taxa de reajuste das despesas e amortização
  extraordinária anual. Sem registro gravado: 4,5%, 4,5% e R$ 0,00 (planilha).
- **Receitas e despesas:** T = total do item no orçamento do exercício (previsão atualizada); T+1 = T × (1 + taxa);
  T+2 = T+1 × (1 + taxa), cada ano arredondado a 2 casas. Itens sazonais (13º, PLR) mantêm o total anual.
- **Parcelas:** uma linha por contrato, de `OrcamentoService.parcelasDerivadas(ano)` em cada ano, sem reajuste — o ano
  cheio e o fim do contrato saem do cronograma (diferente da planilha, que repete o valor de 2027).
- **Amortização extraordinária:** o valor anual das premissas nos três anos.
- **Simulador** só no front, sem gravar, com as fórmulas da planilha.
- **Fora:** usar o Orçamento 2028 real no lugar da projeção quando existir (item "Orçamento 2028" do plano).

## API

`GET /api/v1/projecao/premissas?exercicio=2027` → `{exercicio, taxaReceitas, taxaDespesas, amortizacaoExtraAnual,
gravada}`; `PUT` com o mesmo corpo grava (taxas > −1, amortização ≥ 0; senão 422).

`GET /api/v1/projecao/trienal?exercicio=2027&titularidade=` (vazia ou CONSOLIDADO = todos) → anos [T, T+1, T+2] e
acumulado:

| Bloco | Linhas | Grupos do orçamento |
|---|---|---|
| I. Receitas (A) | uma por item | RECEITA_ORDINARIA, RENDA_EXTRA, RECEITA_FINANCEIRA |
| II. Despesas fixas e correntes (B) | uma por item | DESPESA_FIXA_SAUDE, APORTE_PREVIDENCIA, GASTO_VARIAVEL |
| III. Parcelas contratuais (C) | uma por contrato | derivadas dos contratos ATIVO e CARENCIA_FUTURA |
| Amortização extraordinária | uma | premissa |
| IV. Consolidação | saídas D = B + C; resultado = A − D − amortização extra; necessidade mensal = resultado ÷ 12 (acumulado ÷ 36); comprometimento = C ÷ A (alerta acima de 30%) | — |

Diagnóstico: "SUPERÁVIT TRIENAL" se o resultado acumulado ≥ 0, senão "DÉFICIT ESTRUTURAL".

## Simulador (front)

Entradas: nova despesa mensal, despesa pontual anual, nova receita mensal, mês de início em T (1–12).
- Receitas: T = mensal × (13 − mês); T+1 e T+2 = mensal × 12.
- Despesas: T = mensal × (13 − mês) + pontual; T+1 e T+2 = mensal × 12 + pontual.
- Impacto = receitas − despesas; novo resultado = resultado base + impacto, por ano e acumulado.
- Parecer por ano: "ADEQUADO" se novo ≥ base, senão "EXIGE COMPENSAÇÃO". Geral: impacto acumulado > 0 →
  "APROVADO: melhora o resultado"; = 0 → "NEUTRO: sem impacto"; < 0 → "VETO: aumenta o déficit".

## Tela

Página "Projeção AFO" no menu, depois de Orçamento: filtros de exercício e titularidade, premissas editáveis com
Salvar, KPIs (resultado T, T+1, T+2, acumulado e diagnóstico), matriz dos blocos I a IV e o simulador.

## Fica a critério de quem implementa

Nome das classes, forma do JSON das linhas, layout da página.
