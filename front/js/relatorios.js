/* Balanço Patrimonial, Balancete, Razão, DRE, BO, BF e DFC com filtro de titularidade e período; fechamento mensal. */

const main = montarLayout("relatorios", "Relatórios");
let relatorio = "bp";
let contas = [];

const hoje = hojeISO();
main.innerHTML = `
  <div class="page-header">
    <div><h1 class="page-title">Relatórios</h1>
      <p class="page-subtitle">Visões por titular (Rafael, Marisa, Comum) fecham sozinhas; Consolidado soma as três.</p></div>
    <button type="button" class="btn no-print" onclick="window.print()">🖨 Imprimir / PDF</button>
  </div>
  <div class="tabs-bar no-print">
    <button type="button" class="tab-btn active" data-rel="bp">Balanço Patrimonial</button>
    <button type="button" class="tab-btn" data-rel="balancete">Balancete</button>
    <button type="button" class="tab-btn" data-rel="razao">Razão</button>
    <button type="button" class="tab-btn" data-rel="dre">DRE</button>
    <button type="button" class="tab-btn" data-rel="bo">BO</button>
    <button type="button" class="tab-btn" data-rel="bf">BF</button>
    <button type="button" class="tab-btn" data-rel="dfc">DFC</button>
    <button type="button" class="tab-btn" data-rel="fechamento">Fechamento mensal</button>
  </div>
  <div class="card no-print" id="cardFiltros">
    <div class="filters-row">
      <div class="form-group"><label>Titularidade</label><select class="form-control" id="fTitular">${opcoesTitular("CONSOLIDADO", true)}</select></div>
      <div class="form-group" id="grupoInicio"><label>De</label><input type="date" class="form-control" id="fInicio" value="2027-01-01" /></div>
      <div class="form-group" id="grupoFim"><label id="rotuloFim">Até</label><input type="date" class="form-control" id="fFim" value="${hoje}" /></div>
      <div class="form-group grupo-dre"><label>Periodicidade</label><select class="form-control" id="fPeriodicidade" onchange="ajustarPeriodoDre()">
        <option value="MES">Mês</option><option value="TRIMESTRE">Trimestre</option><option value="ANO">Ano</option></select></div>
      <div class="form-group grupo-dre"><label>Ano</label><input type="number" class="form-control" id="fAno" value="${Math.max(2027, Number(hoje.slice(0, 4)))}" min="2027" /></div>
      <div class="form-group grupo-dre" id="grupoPeriodo"><label>Período</label><select class="form-control" id="fPeriodo"></select></div>
      <div class="form-group" id="grupoConta"><label>Conta</label><select class="form-control" id="fConta"></select></div>
      <div class="form-group"><label>&nbsp;</label><button type="button" class="btn btn-primary" onclick="emitir()">Emitir</button></div>
    </div>
  </div>
  <div id="saida"></div>`;

main.querySelectorAll(".tab-btn").forEach(b => b.addEventListener("click", () => {
  relatorio = b.dataset.rel;
  main.querySelectorAll(".tab-btn").forEach(x => x.classList.toggle("active", x === b));
  ajustarFiltros();
  emitir();
}));

function ajustarFiltros() {
  document.getElementById("cardFiltros").style.display = relatorio === "fechamento" ? "none" : "";
  // DRE, BO, BF e DFC usam periodicidade (mês, trimestre, ano) em vez de datas
  const dre = ["dre", "bo", "bf", "dfc"].includes(relatorio);
  document.getElementById("grupoInicio").style.display = relatorio === "bp" || dre ? "none" : "";
  document.getElementById("grupoFim").style.display = dre ? "none" : "";
  document.querySelectorAll(".grupo-dre").forEach(g => { g.style.display = dre ? "" : "none"; });
  if (dre) document.getElementById("grupoPeriodo").style.display = document.getElementById("fPeriodicidade").value === "ANO" ? "none" : "";
  document.getElementById("grupoConta").style.display = relatorio === "razao" ? "" : "none";
  document.getElementById("rotuloFim").textContent = relatorio === "bp" ? "Posição em" : "Até";
}

function filtros() {
  return {
    titularidade: document.getElementById("fTitular").value,
    inicio: document.getElementById("fInicio").value,
    fim: document.getElementById("fFim").value
  };
}

function selo(ok, textoOk, textoErro) {
  return `<span class="badge ${ok ? "badge-success" : "badge-danger"}">${ok ? textoOk : textoErro}</span>`;
}

async function emitir() {
  const f = filtros();
  const saida = document.getElementById("saida");
  if (relatorio === "fechamento") {
    await renderFechamento(saida);
  } else if (relatorio === "dre") {
    await renderDre(saida);
  } else if (relatorio === "bo") {
    await renderBo(saida);
  } else if (relatorio === "bf") {
    await renderBf(saida);
  } else if (relatorio === "dfc") {
    await renderDfc(saida);
  } else if (relatorio === "bp") {
    const bp = await tentar(() => api("/relatorios/bp", { params: { data: f.fim, titularidade: f.titularidade } }));
    if (bp) saida.innerHTML = renderBp(bp, f);
  } else if (relatorio === "balancete") {
    const b = await tentar(() => api("/relatorios/balancete", { params: f }));
    if (b) saida.innerHTML = renderBalancete(b, f);
  } else {
    const conta = document.getElementById("fConta").value;
    const r = await tentar(() => api("/relatorios/razao", { params: { ...f, conta } }));
    if (r) saida.innerHTML = renderRazao(r, f);
  }
}

function linhasBalanco(linhas) {
  return linhas.map(l => `<tr><td class="nivel-${l.nivel}">${escapeHtml(l.codigo)}</td>
    <td class="nivel-${l.nivel}">${escapeHtml(l.titulo)}</td><td class="num">${formatMoney(l.valor)}</td></tr>`).join("");
}

function renderBp(bp, f) {
  return `<div class="card">
    <div class="card-header"><h3 class="card-title">Balanço Patrimonial em ${formatDateBR(bp.data)} — ${f.titularidade}</h3>
      ${selo(bp.equilibrado, "EQUILIBRADO ✓ Ativo = Passivo + PL", "NÃO FECHA ✗")}</div>
    <div class="grid-2">
      <div class="table-wrap"><table>
        <thead><tr><th colspan="2">ATIVO</th><th class="num">R$</th></tr></thead>
        <tbody>${linhasBalanco(bp.ativo)}</tbody>
        <tfoot><tr><th colspan="2">Total do Ativo</th><th class="num">${formatMoney(bp.totalAtivo)}</th></tr></tfoot>
      </table></div>
      <div class="table-wrap"><table>
        <thead><tr><th colspan="2">PASSIVO</th><th class="num">R$</th></tr></thead>
        <tbody>
          <tr><th colspan="2">2.1 Passivo Circulante (até 12 meses)</th><th class="num">${formatMoney(bp.totalPassivoCirculante)}</th></tr>
          ${linhasBalanco(bp.passivoCirculante)}
          <tr><th colspan="2">2.2 Passivo Não Circulante (após 12 meses)</th><th class="num">${formatMoney(bp.totalPassivoNaoCirculante)}</th></tr>
          ${linhasBalanco(bp.passivoNaoCirculante)}
          <tr><th colspan="2">Total do Passivo</th><th class="num">${formatMoney(bp.totalPassivo)}</th></tr>
          <tr><th colspan="3">PATRIMÔNIO LÍQUIDO</th></tr>
          ${linhasBalanco(bp.patrimonioLiquido)}
          <tr><td></td><td>Resultado de exercícios anteriores</td><td class="num">${formatMoney(bp.resultadoExerciciosAnteriores)}</td></tr>
          <tr><td></td><td>Resultado do exercício</td><td class="num">${formatMoney(bp.resultadoExercicio)}</td></tr>
        </tbody>
        <tfoot>
          <tr><th colspan="2">Total do Patrimônio Líquido</th><th class="num">${formatMoney(bp.totalPatrimonioLiquido)}</th></tr>
          <tr><th colspan="2">Passivo + PL</th><th class="num">${formatMoney(bp.totalPassivoEPatrimonioLiquido)}</th></tr>
        </tfoot>
      </table></div>
    </div></div>`;
}

function renderBalancete(b, f) {
  const linhas = b.linhas.filter(l => l.saldoAnterior || l.debitos || l.creditos || l.saldoFinal);
  return `<div class="card">
    <div class="card-header"><h3 class="card-title">Balancete de ${formatDateBR(b.inicio)} a ${formatDateBR(b.fim)} — ${f.titularidade}</h3>
      ${selo(b.equilibrado, "Débitos = Créditos ✓", "Débitos ≠ Créditos ✗")}</div>
    <div class="table-wrap"><table>
      <thead><tr><th>Código</th><th>Conta</th><th class="num">Saldo anterior</th><th class="num">Débitos</th><th class="num">Créditos</th><th class="num">Saldo final</th></tr></thead>
      <tbody>${linhas.map(l => `<tr>
        <td class="nivel-${l.nivel}">${escapeHtml(l.codigo)}</td><td class="nivel-${l.nivel}">${escapeHtml(l.titulo)}</td>
        <td class="num">${formatMoney(l.saldoAnterior)}</td><td class="num">${formatMoney(l.debitos)}</td>
        <td class="num">${formatMoney(l.creditos)}</td><td class="num">${formatMoney(l.saldoFinal)}</td></tr>`).join("")}</tbody>
      <tfoot><tr><th colspan="3">Totais do período (contas analíticas)</th>
        <th class="num">${formatMoney(b.totalDebitos)}</th><th class="num">${formatMoney(b.totalCreditos)}</th><th></th></tr></tfoot>
    </table></div></div>`;
}

function renderRazao(r, f) {
  return `<div class="card">
    <div class="card-header"><h3 class="card-title">Razão ${escapeHtml(r.codigo)} — ${escapeHtml(r.titulo)} (${f.titularidade})</h3></div>
    <div class="table-wrap"><table>
      <thead><tr><th>Data</th><th>Histórico</th><th>Titular</th><th>Contrapartida</th><th class="num">Débito</th><th class="num">Crédito</th><th class="num">Saldo</th></tr></thead>
      <tbody>
        <tr><td>${formatDateBR(r.inicio)}</td><td colspan="5"><strong>Saldo inicial</strong></td><td class="num"><strong>${formatMoney(r.saldoInicial)}</strong></td></tr>
        ${r.linhas.map(l => `<tr><td>${formatDateBR(l.data)}</td><td>${escapeHtml(l.historico)}</td><td>${badgeTitular(l.titularidade)}</td>
          <td>${escapeHtml(l.contrapartida)}</td>
          <td class="num">${l.natureza === "D" ? formatMoney(l.valor) : ""}</td><td class="num">${l.natureza === "C" ? formatMoney(l.valor) : ""}</td>
          <td class="num">${formatMoney(l.saldo)}</td></tr>`).join("")}
        <tr><td>${formatDateBR(r.fim)}</td><td colspan="5"><strong>Saldo final</strong></td><td class="num"><strong>${formatMoney(r.saldoFinal)}</strong></td></tr>
      </tbody>
    </table></div></div>`;
}

async function iniciar() {
  contas = await api("/contas");
  document.getElementById("fConta").innerHTML = contas
    .map(c => `<option value="${escapeHtml(c.codigo)}">${escapeHtml(c.codigo)} — ${escapeHtml(c.titulo)}</option>`).join("");
  ajustarPeriodoDre();
  ajustarFiltros();
  await emitir();
}

tentar(iniciar);
