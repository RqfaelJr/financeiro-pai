/* DCO — Dashboard de Controle Orçamentário (MGS v1.9, 4.3.2): aba nativa que lê o orçamento, os lançamentos e os
   saldos por destinação do próprio SCF (GET /dco). Sem CSV nem localStorage do protótipo; o FCCP não entra. */

const main = montarLayout("dco", "DCO (Orçamento)");
const MESES_DCO = ["Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez"];
const EXERCICIO_DCO = 2027;
const graficos = {};

const hojeDco = hojeISO();
const mesInicial = hojeDco.startsWith(String(EXERCICIO_DCO)) ? hojeDco.slice(0, 7) : `${EXERCICIO_DCO}-01`;

main.innerHTML = `
  <div class="page-header">
    <div><h1 class="page-title">DCO — Dashboard de Controle Orçamentário ${ajuda(
      "Caixa Livre: dinheiro de livre uso no banco (1.1.1). Valores segregados: Vale Alimentação (só alimentação) e Recursos "
      + "de Terceiros (não são da família) — aparecem no DDR, mas não entram na Disponibilidade Líquida. "
      + "% Executado = (realizado + comprometido) ÷ orçado; compare com o ritmo do mês.")}</h1>
      <p class="page-subtitle">Orçamento × realizado do mês com as regras do BO. Comprometido = parcela de contrato do mês
        ainda não paga (mês corrente e futuros).</p></div>
  </div>
  <div class="card no-print">
    <div class="filters-row">
      <div class="form-group"><label>Mês</label><select class="form-control" id="fMes">
        ${MESES_DCO.map((m, i) => { const v = `${EXERCICIO_DCO}-${String(i + 1).padStart(2, "0")}`;
          return `<option value="${v}" ${v === mesInicial ? "selected" : ""}>${m}/${EXERCICIO_DCO}</option>`; }).join("")}</select></div>
      <div class="form-group"><label>Visão</label><select class="form-control" id="fTitular">${opcoesTitular("CONSOLIDADO", true)}</select></div>
      <div class="form-group"><label>Natureza</label><select class="form-control" id="fNatureza">
        <option value="TODAS">Todas</option><option value="FIXAS">Fixas</option><option value="VARIAVEIS">Variáveis</option></select></div>
    </div>
  </div>
  <div id="dco"></div>`;

["fMes", "fTitular", "fNatureza"].forEach(id => document.getElementById(id).addEventListener("change", carregarDco));

async function carregarDco() {
  const d = await tentar(() => api("/dco", { params: {
    mes: document.getElementById("fMes").value,
    titularidade: document.getElementById("fTitular").value,
    natureza: document.getElementById("fNatureza").value } }));
  if (d) renderDco(d);
}

const pct = v => v === null || v === undefined ? "—" : `${Number(v).toFixed(1).replace(".", ",")}%`;
const COR_SEMAFORO = { VERMELHO: "dco-vermelho", AMARELO: "dco-amarelo", VERDE: "dco-verde" };

function renderDco(d) {
  const k = d.kpis;
  const corExec = d.categorias.length ? semaforoGeral(Number(k.execucaoDespesa)) : "VERDE";
  document.getElementById("dco").innerHTML = `
    <div class="kpi-grid dco-kpis">
      <div class="kpi-card"><div class="kpi-label">Saldo orçamentário disponível ${ajuda("Orçado − realizado − comprometido das despesas do mês.")}</div>
        <div class="kpi-value ${Number(k.saldoDisponivel) < 0 ? "valor-negativo" : ""}">${formatMoney(k.saldoDisponivel)}</div>
        <div class="kpi-sub">Orçado ${formatMoney(k.despesaOrcada)} · Exec. receita ${pct(k.execucaoReceita)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Execução da despesa ${ajuda("(Realizado + comprometido) ÷ orçado. O ritmo é a fração do mês já decorrida: 100% em meses passados, 0% nos futuros.")}</div>
        <div class="kpi-value">${pct(k.execucaoDespesa)}</div>
        <div class="dco-barra"><div class="dco-barra-preench ${COR_SEMAFORO[corExec]}" style="width:${Math.min(Number(k.execucaoDespesa), 100)}%"></div></div>
        <div class="kpi-sub">Ritmo linear do mês: ${pct(d.ritmoLinear)}</div></div>
      <div class="kpi-card"><div class="kpi-label">Resultado orçamentário
          <span class="badge ${Number(k.resultado) >= 0 ? "badge-success" : "badge-danger"}">${Number(k.resultado) >= 0 ? "Superávit" : "Déficit"}</span></div>
        <div class="kpi-value">${formatMoney(k.resultado)}</div>
        <div class="kpi-sub">Receitas ${formatMoney(k.receitaRealizada)} − Despesas ${formatMoney(k.despesaRealizada)}</div>
        <div class="kpi-sub dco-disponibilidade ${Number(k.disponibilidadeLiquida) < 0 ? "valor-negativo" : ""}"
          title="Caixa Livre (${formatMoney(k.caixaLivre)}) − Comprometido (${formatMoney(k.despesaComprometida)})">
          Disponibilidade líquida: ${formatMoney(k.disponibilidadeLiquida)}</div></div>
      <div class="kpi-card ${k.pendencias ? "dco-pendente" : ""}"><div class="kpi-label">Pendências de conciliação ${ajuda("Lançamentos do mês que mexem no banco (1.1.1) e ainda não foram conferidos com o extrato. Concilie na tabela abaixo.")}</div>
        <div class="kpi-value">${k.pendencias} ${k.pendencias === 1 ? "item" : "itens"}</div>
        <div class="kpi-sub">Total pendente: ${formatMoney(k.valorPendente)}</div></div>
    </div>

    <div class="card"><div class="card-header"><h3 class="card-title">Painel de alertas ativos</h3>
      <small>Variáveis: vermelho &gt; 90% · amarelo 75–90% ou acima do ritmo + 15. Fixas: verde até o orçado, vermelho acima</small></div>
      <div class="dco-alertas">${alertasDco(d)}</div></div>

    <div class="dco-faixa">
      <div class="card dco-col-7"><div class="card-header"><h3 class="card-title">Execução por categoria (PCASP Familiar)</h3>
        <small>Barra: realizado · lilás: comprometido · traço: ritmo do mês</small></div>
        ${d.categorias.map(c => bullet(c, Number(d.ritmoLinear))).join("") || "<p class='page-subtitle'>Nenhuma despesa orçada ou realizada no mês.</p>"}</div>
      <div class="card dco-col-5"><div class="card-header"><h3 class="card-title">Orçado × realizado por categoria</h3></div>
        <div class="dco-grafico" style="height:${Math.max(290, d.categorias.length * 34 + 70)}px"><canvas id="gOrcado"></canvas></div></div>
    </div>

    <div class="dco-faixa">
      <div class="card dco-col-7"><div class="card-header"><h3 class="card-title">Tendência acumulada ${EXERCICIO_DCO} (YTD)</h3></div>
        <div class="dco-grafico"><canvas id="gYtd"></canvas></div></div>
      <div class="card dco-col-5"><div class="card-header"><h3 class="card-title">Disponibilidade por destinação (DDR) ${ajuda(
        "Saldos no fim do mês (hoje, no mês corrente). Só o Caixa Livre conta para a Disponibilidade Líquida; Vale Alimentação "
        + "e Recursos de Terceiros são valores segregados.")}</h3></div>
        <div class="dco-grafico"><canvas id="gDdr"></canvas></div>
        <div class="dco-ddr">${d.ddr.map(x => `<div><span>${x.destinacao}${x.segregado ? " <small>(segregado)</small>" : ""}</span>
          <strong>${formatMoney(x.saldo)}</strong></div>`).join("")}</div></div>
    </div>

    <div class="card"><div class="card-header"><h3 class="card-title">Maiores lançamentos do mês</h3>
      <small>Ordenados por valor · concilie com o extrato direto na linha</small></div>
      <div class="table-wrap"><table>
        <thead><tr><th>Data</th><th>Histórico</th><th>Conta</th><th>Titular</th><th>Origem</th><th class="num">Valor</th><th>Conciliação</th></tr></thead>
        <tbody>${d.maioresLancamentos.map(linhaLancamento).join("") || `<tr><td colspan="7">Nenhum lançamento no mês.</td></tr>`}</tbody>
      </table></div></div>`;
  graficosDco(d);
}

/** Barra geral: vermelho só acima do orçado (o total mistura fixas, que cumprem a meta em 100%). */
function semaforoGeral(execucao) {
  return execucao > 100 ? "VERMELHO" : execucao > 90 ? "AMARELO" : "VERDE";
}

function alertasDco(d) {
  const cards = d.categorias.filter(c => c.semaforo !== "VERDE").map(c => `
    <div class="dco-alerta ${COR_SEMAFORO[c.semaforo]}"><strong>${c.semaforo === "VERMELHO"
      ? (c.rotulo === "Estourada" || c.rotulo === "Sem dotação" ? "Categoria estourada" : "Alerta crítico") : "Atenção no ritmo"}: ${escapeHtml(c.titulo)}</strong>
      <small>${c.execucao === null ? "Gasto sem dotação no mês" : `Execução em ${pct(c.execucao)}`}
        (${formatMoney(Number(c.realizado) + Number(c.comprometido))} de ${formatMoney(c.orcado)})</small></div>`);
  if (d.kpis.pendencias) {
    cards.push(`<div class="dco-alerta dco-amarelo"><strong>Conciliação pendente</strong>
      <small>${d.kpis.pendencias} lançamento(s), ${formatMoney(d.kpis.valorPendente)}, aguardando conferência com o extrato.</small></div>`);
  }
  return cards.join("") || `<div class="dco-alerta dco-verde"><strong>Nenhum alerta ativo</strong>
    <small>Todas as categorias dentro do ritmo e lançamentos conciliados.</small></div>`;
}

function bullet(c, ritmo) {
  const orcado = Number(c.orcado);
  const executado = Number(c.realizado) + Number(c.comprometido);
  const escala = Math.max(100, c.execucao === null ? 100 : Number(c.execucao));
  const largura = v => orcado > 0 ? Math.min((v / orcado) * 100 / escala * 100, 100) : (v > 0 ? 100 : 0);
  const real = largura(Number(c.realizado));
  const comp = Math.min(largura(Number(c.comprometido)), 100 - real);
  return `<div class="dco-bullet">
    <div class="dco-bullet-topo"><span><small>${escapeHtml(c.codigoConta)}</small> <strong>${escapeHtml(c.titulo)}</strong>
      <span class="badge">${c.natureza}</span></span>
      <span>${formatMoney(executado)} / ${formatMoney(orcado)}
        <span class="badge dco-badge-${c.semaforo.toLowerCase()}">${pct(c.execucao)} · ${c.rotulo}</span></span></div>
    <div class="dco-bullet-trilho">
      <div class="dco-bullet-real ${COR_SEMAFORO[c.semaforo]}" style="width:${real}%" title="Realizado: ${formatMoney(c.realizado)}"></div>
      <div class="dco-bullet-comp" style="left:${real}%;width:${comp}%" title="Comprometido: ${formatMoney(c.comprometido)}"></div>
      ${escala > 100 ? `<div class="dco-bullet-teto" style="left:${100 / escala * 100}%" title="Orçado (100%)"></div>` : ""}
      <div class="dco-bullet-ritmo" style="left:${Math.min(ritmo, 100) / escala * 100}%" title="Ritmo do mês: ${pct(ritmo)}"></div>
    </div></div>`;
}

function linhaLancamento(l) {
  const sinal = l.tipo === "RECEITA" ? "+" : "";
  const acao = l.conciliado
    ? `<span class="badge badge-success">✓ Conciliado</span>${l.conciliavel
      ? ` <button type="button" class="btn btn-sm" onclick="conciliarDco(${l.id}, false)">Desfazer</button>` : ""}`
    : l.conciliavel ? `<button type="button" class="btn btn-sm btn-primary" onclick="conciliarDco(${l.id}, true)">Conciliar</button>`
      : "<small>—</small>";
  return `<tr><td>${formatDateBR(l.data)}</td><td>${escapeHtml(l.historico)}</td>
    <td><small>${escapeHtml(l.codigoConta)}</small> ${escapeHtml(l.tituloConta)}</td><td>${badgeTitular(l.titularidade)}</td>
    <td><small>${l.origem}</small></td><td class="num ${l.tipo === "RECEITA" ? "valor-positivo" : ""}">${sinal}${formatMoney(l.valor)}</td>
    <td>${acao}</td></tr>`;
}

async function conciliarDco(id, conciliado) {
  const ok = await tentar(() => api(`/lancamentos/${id}/conciliacao`, { method: "POST", body: { conciliado } }));
  if (ok) { toast(conciliado ? "Lançamento conciliado." : "Conciliação desfeita."); carregarDco(); }
}

function graficosDco(d) {
  if (!window.Chart) return;
  Object.values(graficos).forEach(g => g.destroy());
  const reais = { callback: v => `R$ ${Number(v).toLocaleString("pt-BR")}` };
  const dica = ctx => `${ctx.dataset.label || ctx.label}: ${formatMoney(ctx.parsed.y ?? ctx.parsed)}`;
  // Barras horizontais: nome da categoria legível no eixo Y (abreviado), valor no X
  const curto = t => t.length > 30 ? t.slice(0, 29) + "…" : t;
  graficos.orcado = new Chart(document.getElementById("gOrcado"), {
    type: "bar",
    data: { labels: d.categorias.map(c => curto(c.titulo)), datasets: [
      { label: "Orçado", data: d.categorias.map(c => Number(c.orcado)), backgroundColor: "#CBD5E1", borderRadius: 6 },
      { label: "Realizado", data: d.categorias.map(c => Number(c.realizado)), backgroundColor: "#1E3A8A", borderRadius: 6 }] },
    options: { indexAxis: "y", responsive: true, maintainAspectRatio: false,
      datasets: { bar: { barPercentage: 0.85, categoryPercentage: 0.8 } },
      plugins: { tooltip: { callbacks: { title: itens => d.categorias[itens[0].dataIndex].titulo,
        label: ctx => `${ctx.dataset.label}: ${formatMoney(ctx.parsed.x)}` } } },
      scales: { x: { beginAtZero: true, ticks: reais }, y: { ticks: { font: { size: 11 } } } } }
  });
  graficos.ytd = new Chart(document.getElementById("gYtd"), {
    type: "line",
    data: { labels: d.ytd.map(p => MESES_DCO[Number(p.mes.slice(5)) - 1]), datasets: [
      { label: "Receita acumulada", data: d.ytd.map(p => Number(p.receitaAcumulada)), borderColor: "#059669", tension: 0.3 },
      { label: "Despesa acumulada", data: d.ytd.map(p => Number(p.despesaAcumulada)), borderColor: "#DC2626", tension: 0.3 },
      { label: "Saldo acumulado", data: d.ytd.map(p => Number(p.saldoAcumulado)), borderColor: "#1E3A8A",
        backgroundColor: "rgba(30, 58, 138, 0.12)", fill: true, tension: 0.3 }] },
    options: { responsive: true, maintainAspectRatio: false, plugins: { tooltip: { callbacks: { label: dica } } },
      scales: { y: { ticks: reais } } }
  });
  graficos.ddr = new Chart(document.getElementById("gDdr"), {
    type: "doughnut",
    data: { labels: d.ddr.map(x => x.destinacao), datasets: [{ data: d.ddr.map(x => Math.max(Number(x.saldo), 0)),
      backgroundColor: ["#1E3A8A", "#059669", "#D97706"], borderColor: "#FFFFFF", borderWidth: 2 }] },
    options: { responsive: true, maintainAspectRatio: false, cutout: "62%",
      plugins: { legend: { position: "bottom" }, tooltip: { callbacks: { label: ctx => `${ctx.label}: ${formatMoney(ctx.parsed)}` } } } }
  });
}

tentar(carregarDco);
