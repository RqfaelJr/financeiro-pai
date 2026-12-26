/* Balanço Patrimonial, Balancete, Razão, DRE, BO, BF, DFC e Previsto × Realizado com filtro de titularidade e período;
   fechamento mensal. */

const main = montarLayout("relatorios", "Relatórios");
let relatorio = "bp";
let contas = [];

const hoje = hojeISO();
// Antes da virada (hoje em 2026) o período padrão é o exercício base inteiro; depois, do início do ano até hoje
const anoPadrao = Math.max(2027, Number(hoje.slice(0, 4)));
const inicioPadrao = `${anoPadrao}-01-01`;
const fimPadrao = hoje < inicioPadrao ? `${anoPadrao}-12-31` : hoje;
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
    <button type="button" class="tab-btn" data-rel="pr">Previsto × Realizado</button>
    <button type="button" class="tab-btn" data-rel="fechamento">Fechamento mensal</button>
  </div>
  <div class="card no-print" id="cardFiltros">
    <div class="filters-row">
      <div class="form-group"><label>Titularidade</label><select class="form-control" id="fTitular">${opcoesTitular("CONSOLIDADO", true)}</select></div>
      <div class="form-group" id="grupoInicio"><label>De</label><input type="date" class="form-control" id="fInicio" value="${inicioPadrao}" /></div>
      <div class="form-group" id="grupoFim"><label id="rotuloFim">Até</label><input type="date" class="form-control" id="fFim" value="${fimPadrao}" /></div>
      <div class="form-group grupo-dre" id="grupoPeriodicidade"><label>Periodicidade</label><select class="form-control" id="fPeriodicidade" onchange="ajustarPeriodoDre()">
        <option value="MES">Mês</option><option value="TRIMESTRE">Trimestre</option><option value="ANO">Ano</option></select></div>
      <div class="form-group grupo-dre"><label>Ano</label><input type="number" class="form-control" id="fAno" value="${anoPadrao}" min="2027" /></div>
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
  // DRE, BO, BF e DFC usam periodicidade (mês, trimestre, ano) em vez de datas; o Previsto × Realizado, só o mês
  const pr = relatorio === "pr";
  if (pr && document.getElementById("fPeriodicidade").value !== "MES") {
    document.getElementById("fPeriodicidade").value = "MES";
    ajustarPeriodoDre();
  }
  const dre = ["dre", "bo", "bf", "dfc", "pr"].includes(relatorio);
  document.getElementById("grupoInicio").style.display = relatorio === "bp" || dre ? "none" : "";
  document.getElementById("grupoFim").style.display = dre ? "none" : "";
  document.querySelectorAll(".grupo-dre").forEach(g => { g.style.display = dre ? "" : "none"; });
  if (dre) document.getElementById("grupoPeriodo").style.display = document.getElementById("fPeriodicidade").value === "ANO" ? "none" : "";
  if (pr) document.getElementById("grupoPeriodicidade").style.display = "none";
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
  } else if (relatorio === "pr") {
    await renderPrevistoRealizado(saida);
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

/**
 * Ref. hierárquica das linhas do BP pela ordem e pelo nível. Com raiz, a primeira conta do nível mais alto recebe a
 * própria raiz ("1" Ativo, "3" PL); sem raiz, as contas do nível mais alto viram prefixo.1, prefixo.2…
 */
function refsBalanco(linhas, prefixo, comRaiz) {
  if (!linhas.length) return [];
  const topo = Math.min(...linhas.map(l => l.nivel));
  const contadores = [];
  return linhas.map(l => {
    const n = l.nivel - topo;
    contadores[n] = (contadores[n] || 0) + 1;
    contadores.length = n + 1;
    const partes = comRaiz ? contadores.slice(1) : contadores;
    return [prefixo, ...partes].join(".");
  });
}

function linhasBalanco(linhas, prefixo, comRaiz) {
  const refs = refsBalanco(linhas, prefixo, comRaiz);
  return linhas.map((l, i) => `<tr><td class="nivel-${l.nivel}">${refs[i]}</td>
    <td class="nivel-${l.nivel}">${escapeHtml(l.titulo)}</td><td><small>${escapeHtml(l.codigo)}</small></td>
    <td class="num">${formatMoney(l.valor)}</td></tr>`).join("");
}

function renderBp(bp, f) {
  return `<div class="card">
    <div class="card-header"><h3 class="card-title">Balanço Patrimonial em ${formatDateBR(bp.data)} — ${f.titularidade} ${ajuda(
      "Ativo = Passivo + PL: o que a família tem é igual ao que deve mais o patrimônio próprio. A 2.3.1.01 guarda o PL de "
      + "abertura (01/01/2027), a diferença entre bens e dívidas no início do sistema.")}</h3>
      ${selo(bp.equilibrado, "EQUILIBRADO ✓ Ativo = Passivo + PL", "NÃO FECHA ✗")}</div>
    <div class="grid-2 bp-colunas">
      <div class="table-wrap"><table>
        <thead><tr><th>Ref.</th><th>Ativo</th><th>Conta</th><th class="num">R$</th></tr></thead>
        <tbody>${linhasBalanco(bp.ativo, "1", true)}</tbody>
        <tfoot><tr><th colspan="3">Total do Ativo</th><th class="num">${formatMoney(bp.totalAtivo)}</th></tr></tfoot>
      </table></div>
      <div class="table-wrap"><table>
        <thead><tr><th>Ref.</th><th>Passivo</th><th>Conta</th><th class="num">R$</th></tr></thead>
        <tbody>
          <tr><th>2.1</th><th>Passivo Circulante (até 12 meses)</th><th></th><th class="num">${formatMoney(bp.totalPassivoCirculante)}</th></tr>
          ${linhasBalanco(bp.passivoCirculante, "2.1", false)}
          <tr><th>2.2</th><th>Passivo Não Circulante (após 12 meses)</th><th></th><th class="num">${formatMoney(bp.totalPassivoNaoCirculante)}</th></tr>
          ${linhasBalanco(bp.passivoNaoCirculante, "2.2", false)}
          <tr><th></th><th colspan="2">Total do Passivo</th><th class="num">${formatMoney(bp.totalPassivo)}</th></tr>
          <tr><th>3</th><th colspan="3">Patrimônio Líquido</th></tr>
          ${linhasBalanco(bp.patrimonioLiquido, "3.1", true)}
          <tr><td>3.2</td><td>Resultado de exercícios anteriores</td><td></td><td class="num">${formatMoney(bp.resultadoExerciciosAnteriores)}</td></tr>
          <tr><td>3.3</td><td>Resultado do exercício</td><td></td><td class="num">${formatMoney(bp.resultadoExercicio)}</td></tr>
        </tbody>
        <tfoot>
          <tr><th colspan="3">Total do Patrimônio Líquido</th><th class="num">${formatMoney(bp.totalPatrimonioLiquido)}</th></tr>
          <tr><th colspan="3">Passivo + PL</th><th class="num">${formatMoney(bp.totalPassivoEPatrimonioLiquido)}</th></tr>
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
