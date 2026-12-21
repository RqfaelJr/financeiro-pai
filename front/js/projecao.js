/* Projeção trienal AFO (Manual 2.1.2 e 5.4, item 4): premissas gravadas, matriz T/T+1/T+2 e Simulador de Impacto. */

const main = montarLayout("projecao", "Projeção AFO");
let exercicio = 2027;
let titular = "CONSOLIDADO";
let projecao = null;

main.innerHTML = `
  <div class="page-header">
    <div><h1 class="page-title">Projeção Trienal AFO</h1>
      <p class="page-subtitle">Exercício vigente (T) e os dois seguintes (T+1, T+2). Receitas e despesas do orçamento reajustadas
        pelas premissas; parcelas pelo cronograma dos contratos, sem reajuste (ano cheio e fim de contrato incluídos).</p></div>
  </div>
  <div class="card">
    <div class="filters-row">
      <div class="form-group"><label>Exercício (T)</label>
        <input type="number" class="form-control" id="fExercicio" value="${exercicio}" min="2027" max="2099" /></div>
      <div class="form-group"><label>Titular</label>
        <select class="form-control" id="fTitular">${opcoesTitular(titular, true)}</select></div>
    </div>
  </div>
  <div class="card">
    <div class="card-header"><h3 class="card-title">Premissas</h3><span id="premissaOrigem"></span></div>
    <div class="filters-row">
      <div class="form-group"><label>Reajuste das receitas (% a.a.)</label>
        <input type="number" step="0.1" class="form-control" id="pReceitas" /></div>
      <div class="form-group"><label>Reajuste das despesas (% a.a.)</label>
        <input type="number" step="0.1" class="form-control" id="pDespesas" /></div>
      <div class="form-group"><label>Amortização extra anual (R$)</label>
        <input type="number" step="0.01" min="0" class="form-control" id="pAmortizacao" /></div>
      <div class="form-group"><label>&nbsp;</label>
        <button type="button" class="btn btn-primary" id="btnPremissas">Salvar premissas</button></div>
    </div>
  </div>
  <div id="projecao"></div>
  <div class="card">
    <div class="card-header"><h3 class="card-title">Simulador de Impacto Trienal</h3></div>
    <p class="page-subtitle" style="margin-bottom:12px">Teste um projeto ou despesa continuada antes de aprovar. Nada é gravado.</p>
    <div class="filters-row">
      <div class="form-group"><label>Nova despesa mensal (R$)</label><input type="number" step="0.01" class="form-control sim" id="sDespesaMensal" value="0" /></div>
      <div class="form-group"><label>Despesa pontual anual (R$)</label><input type="number" step="0.01" class="form-control sim" id="sDespesaPontual" value="0" /></div>
      <div class="form-group"><label>Nova receita mensal (R$)</label><input type="number" step="0.01" class="form-control sim" id="sReceitaMensal" value="0" /></div>
      <div class="form-group"><label>Mês de início em T (1–12)</label><input type="number" min="1" max="12" class="form-control sim" id="sMesInicio" value="1" /></div>
    </div>
    <div id="simulacao"></div>
  </div>`;

document.getElementById("fExercicio").addEventListener("change", e => { exercicio = Number(e.target.value); carregar(); });
document.getElementById("fTitular").addEventListener("change", e => { titular = e.target.value; carregar(); });
document.getElementById("btnPremissas").addEventListener("click", salvarPremissas);
document.querySelectorAll(".sim").forEach(i => i.addEventListener("input", renderSimulacao));

async function carregar() {
  projecao = await tentar(() => api("/projecao/trienal", { params: { exercicio, titularidade: titular } }));
  if (!projecao) return;
  const p = projecao.premissas;
  document.getElementById("pReceitas").value = (Number(p.taxaReceitas) * 100).toFixed(2);
  document.getElementById("pDespesas").value = (Number(p.taxaDespesas) * 100).toFixed(2);
  document.getElementById("pAmortizacao").value = Number(p.amortizacaoExtraAnual).toFixed(2);
  document.getElementById("premissaOrigem").innerHTML = p.gravada
    ? `<span class="badge badge-success">Gravadas para ${p.exercicio}</span>`
    : `<span class="badge badge-warning">Padrão da planilha (não gravadas)</span>`;
  renderProjecao();
  renderSimulacao();
}

async function salvarPremissas() {
  // Campo vazio não vira 0%: a premissa gravada é a oficial do exercício
  const campos = ["pReceitas", "pDespesas", "pAmortizacao"].map(id => document.getElementById(id).value.trim());
  if (campos.some(v => v === "" || !Number.isFinite(Number(v)))) {
    toast("Preencha as três premissas com números antes de salvar", "error");
    return;
  }
  const body = {
    taxaReceitas: Number(campos[0]) / 100,
    taxaDespesas: Number(campos[1]) / 100,
    amortizacaoExtraAnual: Number(campos[2])
  };
  const ok = await tentar(() => api("/projecao/premissas", { method: "PUT", params: { exercicio }, body }));
  if (ok) {
    toast("Premissas salvas", "success");
    carregar();
  }
}

function pct(v) {
  return v === null || v === undefined ? "—" : `${(Number(v) * 100).toFixed(1).replace(".", ",")}%`;
}

function linhaProj(l, { forte = false, formato = formatMoney, classe = () => "" } = {}) {
  const celulas = [...l.valores, l.acumulado].map(v => `<td class="num ${classe(v)}">${formato(v)}</td>`).join("");
  const titulo = escapeHtml(l.rubrica) + (l.codigoConta ? ` <span class="kpi-sub">${escapeHtml(l.codigoConta)}</span>` : "");
  return `<tr class="${forte ? "row-total" : ""}"><td>${forte ? `<strong>${titulo}</strong>` : titulo}</td>${celulas}</tr>`;
}

function bloco(titulo, linhas, total) {
  return `<tr><td colspan="5"><strong>${titulo}</strong></td></tr>
    ${linhas.map(l => linhaProj(l)).join("")}${linhaProj(total, { forte: true })}`;
}

function renderProjecao() {
  const d = projecao;
  const negativo = v => (Number(v) < 0 ? "negative" : "");
  const alerta = v => (v !== null && Number(v) > 0.3 ? "negative" : "");
  const kpi = (rotulo, v) => `<div class="kpi-card"><div class="kpi-label">${rotulo}</div>
    <div class="kpi-value ${negativo(v)}">${formatMoney(v)}</div></div>`;
  document.getElementById("projecao").innerHTML = `
    <div class="card">
      <div class="card-header"><h3 class="card-title">Síntese do resultado orçamentário trienal — ${titular}</h3>
        <span class="badge ${{ "SUPERÁVIT TRIENAL": "badge-success", "SEM ORÇAMENTO": "badge-warning" }[d.diagnostico] || "badge-danger"}">${escapeHtml(d.diagnostico)}</span></div>
      <div class="kpi-grid">
        ${d.anos.map((a, i) => kpi(`Resultado ${a} (${["T", "T+1", "T+2"][i]})`, d.resultado.valores[i])).join("")}
        ${kpi("Acumulado trienal", d.resultado.acumulado)}
      </div>
    </div>
    <div class="card">
      <div class="card-header"><h3 class="card-title">Matriz orçamentária plurianual</h3></div>
      <div class="table-wrap"><table>
        <thead><tr><th>Linha orçamentária</th>${d.anos.map((a, i) => `<th class="num">${a} (${["T", "T+1", "T+2"][i]})</th>`).join("")}
          <th class="num">Acumulado</th></tr></thead>
        <tbody>
          ${bloco("I. Receitas orçamentárias projetadas", d.receitas, d.totalReceitas)}
          ${bloco("II. Despesas fixas e correntes projetadas", d.despesas, d.totalDespesas)}
          ${bloco("III. Compromissos contratuais de dívidas", d.parcelas, d.totalParcelas)}
          ${linhaProj(d.amortizacaoExtra)}
          <tr><td colspan="5"><strong>IV. Consolidação e indicadores</strong></td></tr>
          ${linhaProj(d.totalSaidas, { forte: true })}
          ${linhaProj(d.resultado, { forte: true, classe: negativo })}
          ${linhaProj(d.necessidadeMensal, { classe: negativo })}
          ${linhaProj(d.comprometimento, { formato: pct, classe: alerta })}
        </tbody>
      </table></div>
      <p class="page-subtitle" style="margin-top:12px">Comprometimento em vermelho acima de 30% da receita (alerta LRF).
        Na necessidade média mensal, o Acumulado é a média mensal no triênio (resultado acumulado ÷ 36).</p>
    </div>`;
}

function renderSimulacao() {
  if (!projecao) return;
  const n = id => Number(document.getElementById(id).value) || 0;
  const mes = Math.min(12, Math.max(1, Math.round(n("sMesInicio")) || 1));
  // O campo mostra o mês que o cálculo usou (15 vira 12); vazio fica vazio enquanto se digita
  const campoMes = document.getElementById("sMesInicio");
  if (campoMes.value !== "" && Number(campoMes.value) !== mes) campoMes.value = mes;
  const base = projecao.resultado.valores.map(Number);
  const s = simularImpacto(base, {
    despesaMensal: n("sDespesaMensal"), despesaPontual: n("sDespesaPontual"), receitaMensal: n("sReceitaMensal"), mesInicio: mes
  });
  const somaBase = base.reduce((a, b) => a + b, 0);
  const linha = (rotulo, valores, total, forte) => `<tr class="${forte ? "row-total" : ""}"><td>${rotulo}</td>
    ${valores.map(v => `<td class="num ${v < 0 ? "negative" : ""}">${formatMoney(v)}</td>`).join("")}
    <td class="num ${total < 0 ? "negative" : ""}">${formatMoney(total)}</td></tr>`;
  const soma = v => v.reduce((a, b) => a + b, 0);
  const classeGeral = s.parecerGeral.startsWith("VETO") ? "badge-danger" : s.parecerGeral.startsWith("APROVADO") ? "badge-success" : "badge-warning";
  document.getElementById("simulacao").innerHTML = `
    <div class="table-wrap"><table>
      <thead><tr><th>Impacto fiscal</th>${projecao.anos.map(a => `<th class="num">${a}</th>`).join("")}<th class="num">Acumulado</th></tr></thead>
      <tbody>
        ${linha("(+) Acréscimo em receitas", s.receitas, soma(s.receitas))}
        ${linha("(−) Acréscimo em despesas (mensal + pontual)", s.despesas.map(v => -v), -soma(s.despesas))}
        ${linha("(=) Impacto líquido", s.impacto, s.acumulado.impacto, true)}
        ${linha("Resultado original (cenário base)", base, somaBase)}
        ${linha("(=) Novo resultado consolidado", s.novo, s.acumulado.novo, true)}
        <tr><td>Parecer</td>${s.pareceres.map(p => `<td class="num"><span class="badge ${p === "ADEQUADO" ? "badge-success" : "badge-danger"}">${p}</span></td>`).join("")}<td></td></tr>
      </tbody>
    </table></div>
    <p style="margin-top:12px"><span class="badge ${classeGeral}">${s.parecerGeral}</span></p>`;
}

tentar(carregar);
