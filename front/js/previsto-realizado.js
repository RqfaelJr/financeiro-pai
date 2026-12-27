/* Previsto × Realizado por conta (aba de Relatórios): mês escolhido e acumulado no ano, com as regras do BO. */

const GRUPOS_PR = [
  { ref: "1", titulo: "RECEITAS", prefixo: "4.", receita: true },
  { ref: "2", titulo: "DESPESAS", prefixo: "3." },
  { ref: "3", titulo: "PARCELAS E AMORTIZAÇÃO DE DÍVIDAS", prefixo: "2." },
  { ref: "4", titulo: "INVESTIMENTOS / RESERVA (PREVIDÊNCIA)", prefixo: "1.2." }
];

async function renderPrevistoRealizado(saida) {
  const ano = Number(document.getElementById("fAno").value);
  const mes = Number(document.getElementById("fPeriodo").value);
  const titularidade = document.getElementById("fTitular").value;
  const linhas = await tentar(() => api("/relatorios/previsto-realizado", { params: { exercicio: ano, titularidade } }));
  if (!linhas) return;

  // Uma entrada por conta: valores do mês escolhido e acumulados de janeiro até ele
  const contas = new Map();
  for (const l of linhas) {
    if (l.mes > mes) continue;
    const c = contas.get(l.codigoConta) || { codigo: l.codigoConta, titulo: l.tituloConta, mes: zerosPr(), acumulado: zerosPr() };
    somarPr(c.acumulado, l);
    if (l.mes === mes) somarPr(c.mes, l);
    contas.set(l.codigoConta, c);
  }

  const temCapital = [...contas.values()].some(c => centavos(c.acumulado.capital) !== 0);
  const colunas = temCapital ? 10 : 9;
  const corpo = GRUPOS_PR.map(g => {
    const doGrupo = [...contas.values()].filter(c => c.codigo.startsWith(g.prefixo))
      .filter(c => Object.values(c.acumulado).some(v => centavos(v) !== 0))
      .sort((a, b) => a.codigo.localeCompare(b.codigo, "pt-BR", { numeric: true }));
    if (!doGrupo.length) return "";
    const total = { mes: zerosPr(), acumulado: zerosPr() };
    doGrupo.forEach(c => { acumularPr(total.mes, c.mes); acumularPr(total.acumulado, c.acumulado); });
    return `<tr class="row-total"><td class="nivel-1">${g.ref}</td><td class="nivel-1" colspan="${colunas - 1}"><strong>${g.titulo}</strong></td></tr>
      ${doGrupo.map((c, i) => linhaPr(`${g.ref}.${i + 1}`, c.codigo, c.titulo, c, g.receita, temCapital, false)).join("")}
      ${linhaPr("", "", `Total ${g.titulo.toLowerCase()}`, total, g.receita, temCapital, true)}`;
  }).join("");

  saida.innerHTML = `<div class="card">
    <div class="card-header"><h3 class="card-title">Previsto × Realizado — ${MESES_DRE[mes - 1]}/${ano} — ${titularidade}</h3></div>
    <p class="page-subtitle" style="margin-bottom:12px">Por conta, com as regras do BO: parcela cheia (juros + amortização) na conta
      do contrato; abertura, ajustes de contrato e VA fora. Desvio = realizado − previsto (em vermelho quando desfavorável:
      receita abaixo ou gasto acima do previsto) e em verde quando favorável.${temCapital ? " Captações e resgates ficam em Entrada de capital, fora do desvio." : ""}</p>
    <div class="table-wrap"><table>
      <thead>
        <tr><th rowspan="2">Ref.</th><th rowspan="2">Descrição</th><th rowspan="2">Conta</th>
          <th class="num" colspan="3">${MESES_DRE[mes - 1]}</th><th class="num" colspan="${temCapital ? 4 : 3}">Acumulado no ano</th></tr>
        <tr><th class="num">Previsto</th><th class="num">Realizado</th><th class="num">Desvio</th>
          <th class="num">Previsto</th><th class="num">Realizado</th><th class="num">Desvio</th>
          ${temCapital ? `<th class="num">Entrada de capital</th>` : ""}</tr>
      </thead>
      <tbody>${corpo || `<tr><td colspan="${colunas}">Sem orçamento nem lançamentos no período.</td></tr>`}</tbody>
    </table></div></div>`;
}

function linhaPr(ref, codigo, titulo, c, receita, temCapital, total) {
  // Receita: desvio negativo é desfavorável; despesa, dívida e investimento: positivo. Favorável em verde, zero sem cor
  const cor = v => v === 0 ? "" : (receita ? v < 0 : v > 0) ? ` class="num desvio-desfavoravel"` : ` class="num desvio-favoravel"`;
  const desvioMes = centavos(c.mes.realizado - c.mes.previsto);
  const desvioAcum = centavos(c.acumulado.realizado - c.acumulado.previsto);
  return `<tr class="${total ? "row-total" : ""}">
    <td class="nivel-2">${ref}</td><td class="nivel-2">${escapeHtml(titulo)}</td><td><small>${escapeHtml(codigo)}</small></td>
    <td class="num">${formatMoney(c.mes.previsto)}</td><td class="num">${formatMoney(c.mes.realizado)}</td>
    <td${cor(desvioMes) || ` class="num"`}>${formatMoney(desvioMes)}</td>
    <td class="num">${formatMoney(c.acumulado.previsto)}</td><td class="num">${formatMoney(c.acumulado.realizado)}</td>
    <td${cor(desvioAcum) || ` class="num"`}>${formatMoney(desvioAcum)}</td>
    ${temCapital ? `<td class="num">${formatMoney(c.acumulado.capital)}</td>` : ""}</tr>`;
}

/** Soma em ponto flutuante volta aos centavos (sem "-R$ 0,00"). */
function centavos(v) {
  return Math.round(v * 100) / 100 || 0;
}

function zerosPr() {
  return { previsto: 0, realizado: 0, capital: 0 };
}

function somarPr(alvo, l) {
  alvo.previsto += Number(l.previsto);
  alvo.realizado += Number(l.realizado);
  alvo.capital += Number(l.entradaCapital);
}

function acumularPr(alvo, origem) {
  alvo.previsto += origem.previsto;
  alvo.realizado += origem.realizado;
  alvo.capital += origem.capital;
}
