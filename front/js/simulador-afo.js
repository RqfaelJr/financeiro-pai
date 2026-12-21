/* Simulador de Impacto Trienal (Manual 4.1.1; aba 7, quadro 4): só na tela, não grava nada. */

/**
 * base: resultado orçamentário de T, T+1 e T+2. Em T, os valores mensais contam do mês de início até dezembro; em T+1 e
 * T+2, os 12 meses. A despesa pontual entra nos três anos, como na planilha.
 */
function simularImpacto(base, { despesaMensal = 0, despesaPontual = 0, receitaMensal = 0, mesInicio = 1 }) {
  const meses = [13 - mesInicio, 12, 12];
  const receitas = meses.map(m => receitaMensal * m);
  const despesas = meses.map(m => despesaMensal * m + despesaPontual);
  const impacto = receitas.map((r, i) => r - despesas[i]);
  const novo = base.map((b, i) => b + impacto[i]);
  const pareceres = novo.map((n, i) => (n >= base[i] ? "ADEQUADO" : "EXIGE COMPENSAÇÃO"));
  const soma = v => v.reduce((a, b) => a + b, 0);
  const impactoTotal = soma(impacto);
  const parecerGeral = impactoTotal > 0 ? "APROVADO: melhora o resultado"
    : impactoTotal === 0 ? "NEUTRO: sem impacto" : "VETO: aumenta o déficit";
  return { receitas, despesas, impacto, novo, pareceres, acumulado: { impacto: impactoTotal, novo: soma(novo) }, parecerGeral };
}

if (typeof module !== "undefined") module.exports = { simularImpacto };
