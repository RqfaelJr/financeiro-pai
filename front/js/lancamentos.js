/* Lançamentos em partidas dobradas: lista com filtros (período, titular, conta, busca) e modal composto. */

const main = montarLayout("lancamentos", "Lançamentos");
let contasLancaveis = [];
let lancamentos = [];
let titularEditadoAMao = false;
let mesesFechados = new Set();
let tetosPorData = {};
let lancamentoEditado = null;

const hoje = hojeISO();
main.innerHTML = `
  <div class="page-header">
    <div><h1 class="page-title">Lançamentos</h1>
      <p class="page-subtitle">Escrituração em partidas dobradas — a soma dos débitos precisa igualar a dos créditos</p></div>
    <button type="button" class="btn btn-primary" onclick="modalLancamento()">+ Novo lançamento</button>
  </div>
  <div class="card">
    <div class="filters-row">
      <div class="form-group"><label>De</label><input type="date" class="form-control" id="fInicio" value="${primeiroDiaDoMes(hoje)}" /></div>
      <div class="form-group"><label>Até</label><input type="date" class="form-control" id="fFim" value="${ultimoDiaDoMes(hoje)}" /></div>
      <div class="form-group"><label>Titular</label><select class="form-control" id="fTitular">${opcoesTitular("CONSOLIDADO", true)}</select></div>
      <div class="form-group"><label>Conta (sintética inclui as filhas)</label><select class="form-control" id="fConta"><option value="">Todas</option></select></div>
      <div class="form-group"><label>Lado</label><select class="form-control" id="fLado">
        <option value="">Débito ou crédito</option><option value="D">Só débito</option><option value="C">Só crédito</option></select></div>
      <div class="form-group"><label>Busca no histórico</label><input class="form-control" id="fTexto" placeholder="Ex.: celesc" /></div>
      <div class="form-group"><label>&nbsp;</label><button type="button" class="btn btn-primary" onclick="renderLista()">Filtrar</button></div>
      <div class="form-group"><label>&nbsp;</label><button type="button" class="btn" onclick="limparFiltros()">Limpar</button></div>
    </div>
    <div class="table-wrap"><table>
      <thead><tr><th>Data</th><th>Histórico</th><th>Titular</th><th>Débitos</th><th>Créditos</th><th class="num">Valor</th><th>Origem</th><th></th></tr></thead>
      <tbody id="corpoLista"></tbody>
    </table></div>
    <p class="page-subtitle" id="resumoLista" style="margin-top:8px"></p>
  </div>`;
document.getElementById("fTexto").addEventListener("keydown", e => { if (e.key === "Enter") renderLista(); });

async function carregar() {
  let periodos, todasAsContas;
  [contasLancaveis, todasAsContas, periodos] = await Promise.all([
    api("/contas", { params: { lancaveis: true } }), api("/contas"), api("/periodos")]);
  const filtroConta = document.getElementById("fConta");
  const escolhida = filtroConta.value;
  filtroConta.innerHTML = `<option value="">Todas</option>` + todasAsContas.map(c =>
    `<option value="${c.id}" ${String(c.id) === escolhida ? "selected" : ""}>${escapeHtml(c.codigo)} — ${escapeHtml(c.titulo)}</option>`).join("");
  mesesFechados = new Set(periodos.fechados);
  tetosPorData = {};
  await renderLista();
}

function limparFiltros() {
  ["fInicio", "fFim", "fConta", "fLado", "fTexto"].forEach(id => { document.getElementById(id).value = ""; });
  document.getElementById("fTitular").value = "CONSOLIDADO";
  renderLista();
}

/** Mês fechado: só estorno. Estorno e estornado não mudam mais. */
function acoes(l) {
  if (l.origem === "ESTORNO") return `<span class="badge badge-info">estorno</span>`;
  if (l.estornado) return `<span class="badge badge-warning">estornado</span>`;
  const fechado = mesesFechados.has(l.data.slice(0, 7));
  if (l.origem === "ABERTURA") return fechado ? "<small>mês fechado</small>" : "<small>edite pelo saldo inicial</small>";
  return `${fechado ? `<small>mês fechado</small>` : `
    <button type="button" class="btn btn-sm" onclick="modalLancamento(${l.id})">Editar</button>
    <button type="button" class="btn btn-sm btn-danger-soft" onclick="excluir(${l.id})">Excluir</button>`}
    <button type="button" class="btn btn-sm" onclick="modalEstorno(${l.id})">Estornar</button>`;
}

function modalEstorno(id) {
  const l = lancamentos.find(x => x.id === id);
  abrirModal({
    titulo: "Estornar lançamento",
    corpo: `<p class="page-subtitle" style="margin-bottom:12px">${formatDateBR(l.data)} — ${escapeHtml(l.historico)}
        (${formatMoney(l.valor)}). O estorno lança as mesmas partidas em sentido inverso, num mês aberto.</p>
      <div class="grid-2">
        <div class="form-group"><label>Data do estorno</label><input type="date" class="form-control" id="mDataEstorno" value="${hoje}" /></div>
        <div class="form-group"><label>Motivo</label><input class="form-control" id="mMotivoEstorno" /></div>
      </div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" onclick="estornar(${id})">Estornar</button>`
  });
}

async function estornar(id) {
  const body = { data: document.getElementById("mDataEstorno").value, motivo: document.getElementById("mMotivoEstorno").value.trim() };
  const ok = await tentar(() => api(`/lancamentos/${id}/estorno`, { method: "POST", body }));
  if (ok) { fecharModal(); toast("Lançamento estornado."); carregar(); }
}

/** Os filtros vão para a API; a lista guarda só o que voltou. */
async function renderLista() {
  const v = id => document.getElementById(id).value;
  const filtrados = await tentar(() => api("/lancamentos", { params: {
    inicio: v("fInicio"), fim: v("fFim"), titularidade: v("fTitular"), contaId: v("fConta"), lado: v("fLado"), texto: v("fTexto").trim()
  } }));
  if (!filtrados) return;
  lancamentos = filtrados;
  const total = filtrados.reduce((s, l) => s + Number(l.valor), 0);
  document.getElementById("resumoLista").textContent =
    `${filtrados.length} lançamento${filtrados.length === 1 ? "" : "s"} — ${formatMoney(total)} em débitos`;
  const lado = (l, n) => l.partidas.filter(p => p.natureza === n)
    .map(p => `${escapeHtml(p.codigoConta)} <small>${formatMoney(p.valor)}</small>`).join("<br>");
  document.getElementById("corpoLista").innerHTML = filtrados.map(l => `
    <tr>
      <td>${formatDateBR(l.data)}</td>
      <td>${escapeHtml(l.historico)}${l.idExterno ? `<br><small>${escapeHtml(l.idExterno)}</small>` : ""}</td>
      <td>${badgeTitular(l.titularidade)}</td>
      <td>${lado(l, "D")}</td><td>${lado(l, "C")}</td>
      <td class="num">${formatMoney(l.valor)}</td>
      <td><small>${l.origem}</small></td>
      <td class="acoes">${acoes(l)}</td>
    </tr>`).join("") || `<tr><td colspan="8">Nenhum lançamento com esses filtros.</td></tr>`;
}

function modalLancamento(id) {
  const l = lancamentos.find(x => x.id === id);
  titularEditadoAMao = Boolean(l);
  lancamentoEditado = l || null;
  abrirModal({
    titulo: l ? "Editar lançamento" : "Novo lançamento",
    corpo: `
      <div class="grid-2">
        <div class="form-group"><label>Data de competência</label><input type="date" class="form-control" id="mData" value="${l ? l.data : hoje}" onchange="avisoNorma3()" /></div>
        <div class="form-group"><label>Titular</label>
          <select class="form-control" id="mTitular" onchange="titularEditadoAMao = true">${opcoesTitular(l ? l.titularidade : "COMUM")}</select></div>
        <div class="form-group"><label>Categoria ${ajuda("Etiqueta gerencial opcional, só para filtrar e agrupar lançamentos. Não altera o Balanço nem a DRE.")}</label><input class="form-control" id="mCategoria" value="${escapeHtml(l ? l.categoria : "")}" /></div>
        <div class="form-group"><label>Histórico</label><input class="form-control" id="mHistorico" value="${escapeHtml(l ? l.historico : "")}" /></div>
      </div>
      <h4 style="margin:12px 0 8px">Partidas</h4>
      <div id="linhasPartidas"></div>
      <button type="button" class="btn btn-sm" onclick="adicionarLinha()">+ Linha</button>
      <div class="totais-partidas" id="totais"></div>
      <div id="avisoNorma3" style="margin-top:12px"></div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" id="btnSalvar" onclick="salvar(${l ? l.id : "null"})">Salvar</button>`
  });
  const partidas = l ? l.partidas : [{ natureza: "D" }, { natureza: "C" }];
  partidas.forEach(p => adicionarLinha(p));
  atualizarTotais();
}

function adicionarLinha(p = { natureza: "D" }) {
  const div = document.createElement("div");
  div.className = "partida-row";
  if (p.contratoId) div.dataset.contratoId = p.contratoId;
  div.innerHTML = `
    <select class="form-control p-conta"><option value="">Conta…</option>${opcoesConta(contasLancaveis, p.contaId)}</select>
    <select class="form-control p-natureza"><option value="D" ${p.natureza === "D" ? "selected" : ""}>Débito</option>
      <option value="C" ${p.natureza === "C" ? "selected" : ""}>Crédito</option></select>
    <input class="form-control p-valor" placeholder="0,00" value="${p.valor ?? ""}" />
    <button type="button" class="btn btn-sm btn-danger-soft" title="Remover linha">✕</button>`;
  div.querySelector("button").addEventListener("click", () => { div.remove(); atualizarTotais(); });
  div.querySelectorAll("select, input").forEach(el => el.addEventListener("input", atualizarTotais));
  div.querySelector(".p-conta").addEventListener("change", e => sugerirTitular(Number(e.target.value)));
  document.getElementById("linhasPartidas").appendChild(div);
}

function sugerirTitular(contaId) {
  const conta = contasLancaveis.find(c => c.id === contaId);
  if (!titularEditadoAMao && conta && conta.titularidadeSugerida) {
    document.getElementById("mTitular").value = conta.titularidadeSugerida;
  }
}

function lerPartidas() {
  return [...document.querySelectorAll("#linhasPartidas .partida-row")].map(r => ({
    contaId: Number(r.querySelector(".p-conta").value) || null,
    natureza: r.querySelector(".p-natureza").value,
    valor: parseNumber(r.querySelector(".p-valor").value),
    contratoId: r.dataset.contratoId ? Number(r.dataset.contratoId) : null
  }));
}

function atualizarTotais() {
  const partidas = lerPartidas();
  const soma = n => partidas.filter(p => p.natureza === n).reduce((s, p) => s + p.valor, 0);
  const d = Math.round(soma("D") * 100), c = Math.round(soma("C") * 100);
  const valido = d > 0 && d === c && partidas.every(p => p.contaId && p.valor > 0);
  document.getElementById("totais").innerHTML = `
    <span>Débitos: <strong>${formatMoney(d / 100)}</strong></span>
    <span>Créditos: <strong>${formatMoney(c / 100)}</strong></span>
    <span class="badge ${valido ? "badge-success" : "badge-danger"}">${valido ? "Equilibrado ✓" : `Diferença ${formatMoney((d - c) / 100)}`}</span>`;
  document.getElementById("btnSalvar").disabled = !valido;
  avisoNorma3();
}

/* ------------------------- Norma 3: teto de gastos variáveis ------------------------- */

/** Débitos − créditos nas contas de gasto variável. */
function valorVariavel(partidas) {
  return partidas.reduce((s, p) => {
    const conta = contasLancaveis.find(c => c.id === p.contaId);
    if (!conta || !conta.gastoVariavel) return s;
    return s + (p.natureza === "D" ? Number(p.valor) : -Number(p.valor));
  }, 0);
}

function tetoDe(data) {
  if (!tetosPorData[data]) tetosPorData[data] = api("/orcamento/teto-variavel", { params: { data } });
  return tetosPorData[data];
}

/** Aviso amarelo em 80% e vermelho em 100% do teto, contando este lançamento; nunca bloqueia. */
async function avisoNorma3() {
  const el = document.getElementById("avisoNorma3");
  const data = document.getElementById("mData") && document.getElementById("mData").value;
  const valor = valorVariavel(lerPartidas());
  if (!el || !data || valor <= 0) { if (el) el.innerHTML = ""; return; }
  let teto;
  try { teto = await tetoDe(data); } catch (e) { el.innerHTML = ""; return; }
  // Na edição, o valor antigo já está no consumido do período em que o lançamento estava
  const antigo = p => lancamentoEditado && lancamentoEditado.data >= p.inicio && lancamentoEditado.data <= p.fim
    ? valorVariavel(lancamentoEditado.partidas) : 0;
  const linha = (rotulo, p) => {
    if (p.nivel === "SEM_TETO") return { nivel: 0, texto: `${rotulo}: sem teto no orçamento` };
    const consumo = Number(p.consumido) - antigo(p) + valor;
    const pct = consumo / Number(p.teto) * 100;
    return { nivel: pct >= 100 ? 2 : pct >= 80 ? 1 : 0,
      texto: `${rotulo}: ${formatMoney(consumo)} de ${formatMoney(p.teto)} (${pct.toFixed(0)}%)` };
  };
  const mes = linha("Mês", teto.mes);
  const semana = linha(`Semana ${formatDateBR(teto.semana.inicio).slice(0, 5)}–${formatDateBR(teto.semana.fim).slice(0, 5)}`, teto.semana);
  const nivel = Math.max(mes.nivel, semana.nivel);
  el.innerHTML = `<div class="alert-box ${["alert-info", "alert-warning", "alert-danger"][nivel]}">
    <strong>Norma 3 — gastos variáveis${nivel === 2 ? ": teto estourado" : nivel === 1 ? ": acima de 80% do teto" : ""}</strong><br>
    ${mes.texto} · ${semana.texto}<br><small>Com este lançamento. O aviso não impede salvar.</small></div>`;
}

async function salvar(id) {
  const body = {
    data: document.getElementById("mData").value,
    titularidade: document.getElementById("mTitular").value,
    categoria: document.getElementById("mCategoria").value,
    historico: document.getElementById("mHistorico").value,
    partidas: lerPartidas()
  };
  const ok = await tentar(() => id ? api(`/lancamentos/${id}`, { method: "PUT", body }) : api("/lancamentos", { method: "POST", body }));
  if (ok) { fecharModal(); toast("Lançamento salvo."); carregar(); }
}

/** Exclusão só depois de confirmar o resumo; mês fechado é barrado no backend (corrigir por estorno). */
function excluir(id) {
  const l = lancamentos.find(x => x.id === id);
  const partidas = l.partidas.map(p => `${p.natureza === "D" ? "D" : "C"} ${escapeHtml(p.codigoConta)} ${escapeHtml(p.tituloConta)}
    — ${formatMoney(p.valor)}`).join("<br>");
  confirmarAcao({
    titulo: "Excluir lançamento",
    resumo: [["Data", formatDateBR(l.data)], ["Histórico", escapeHtml(l.historico)], ["Titular", badgeTitular(l.titularidade)],
      ["Valor", formatMoney(l.valor)], ["Contas", partidas]],
    aviso: "A exclusão apaga o lançamento de vez. Para corrigir mantendo o rastro, use Estornar.",
    rotulo: "Confirmar exclusão",
    perigo: true,
    acao: async () => {
      await api(`/lancamentos/${id}`, { method: "DELETE" });
      toast("Lançamento excluído.");
      carregar();
    }
  });
}

tentar(carregar);
