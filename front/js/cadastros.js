/* Cadastros: plano de contas (árvore) e contratos de passivo (Método Avalanche). */

const main = montarLayout("cadastros", "Cadastros");
const DFCS = ["OPERACIONAL", "INVESTIMENTO", "FINANCIAMENTO", "NAO_SE_APLICA"];
const REGIMES = ["", "CAIXA", "COMPETENCIA", "COMPETENCIA_PROVISAO", "BENEFICIO_VA", "ORCAMENTARIO", "CONTROLE"];
const STATUS_CONTRATO = ["ATIVO", "CARENCIA_FUTURA", "ATRASADO_ACORDO", "QUITADO"];

let aba = "contas";
let contas = [];

main.innerHTML = `
  <div class="page-header">
    <div><h1 class="page-title">Cadastros</h1>
      <p class="page-subtitle">Plano de Contas Familiar (C.G.S.CC) e inventário de dívidas</p></div>
  </div>
  <div class="tabs-bar">
    <button type="button" class="tab-btn active" data-aba="contas">Plano de Contas</button>
    <button type="button" class="tab-btn" data-aba="contratos">Contratos / Método Avalanche</button>
  </div>
  <div id="conteudo"></div>`;

main.querySelectorAll(".tab-btn").forEach(b => b.addEventListener("click", () => {
  aba = b.dataset.aba;
  main.querySelectorAll(".tab-btn").forEach(x => x.classList.toggle("active", x === b));
  render();
}));

async function render() {
  contas = await api("/contas");
  if (aba === "contas") renderContas();
  else await renderContratos();
}

/* ------------------------------ Plano de contas ------------------------------ */

function renderContas() {
  document.getElementById("conteudo").innerHTML = `
    <div class="card">
      <div class="card-header"><h3 class="card-title">Plano de Contas (${contas.length}) ${ajuda(
        "Editar: conta sem lançamento libera tudo (inclusive código, classe e natureza); com lançamento, só título e atributos. "
        + "Inativar: tira a conta das telas de lançamento sem apagar o histórico (Reativar desfaz). Nenhuma conta é excluída.")}</h3>
        <button type="button" class="btn btn-sm btn-primary" onclick="modalConta()">+ Nova conta analítica</button></div>
      <p class="page-subtitle" style="margin-bottom:12px">Contas sintéticas são criadas automaticamente a partir do código.
        Saldo inicial vale para 01/01/2027 e gera o lançamento de abertura do titular.</p>
      <div class="table-wrap"><table>
        <thead><tr><th>Código</th><th>Título</th><th>Tipo</th><th>Natureza</th><th>DFC</th><th>Sugestão de titular</th><th>Status</th><th></th></tr></thead>
        <tbody>${contas.map(linhaConta).join("")}</tbody>
      </table></div>
    </div>`;
}

/** Ajuda das contas que mais geram dúvida no dia a dia. */
const AJUDA_CONTA = {
  "2.1.2.01": "Cartão Ourocard: a despesa entra pela data da compra (competência) contra esta conta; o pagamento da fatura só "
    + "baixa o passivo (D 2.1.2.01 / C banco) e não duplica o gasto.",
  "1.1.3.01": "Folha de Pagamento a Liquidar: precisa fechar o mês em R$ 0,00. Se sobrar valor, falta lançar algum desconto "
    + "da folha ou o líquido recebido no banco.",
  "2.3.1.01": "Patrimônio Líquido de abertura (01/01/2027): diferença entre bens e dívidas no início. Mantém Ativo = Passivo + PL."
};

function linhaConta(c) {
  const nivel = c.codigo.split(".").length;
  const analitica = c.tipo === "ANALITICA";
  const patrimonial = c.codigo.startsWith("1.") || c.codigo.startsWith("2.1.") || c.codigo.startsWith("2.2.");
  return `<tr class="${c.status === "INATIVA" ? "linha-inativa" : ""}">
    <td class="nivel-${nivel}">${escapeHtml(c.codigo)}</td>
    <td class="nivel-${nivel}">${escapeHtml(c.titulo)}${AJUDA_CONTA[c.codigo] ? " " + ajuda(AJUDA_CONTA[c.codigo]) : ""}${c.gastoVariavel ? ` <span class="badge badge-warning" title="Consome o teto da Norma 3">variável</span>` : ""}</td>
    <td>${c.tipo === "SINTETICA" ? "Sintética" : "Analítica"}</td>
    <td>${c.natureza === "DEVEDORA" ? "Devedora" : "Credora"}</td>
    <td>${analitica ? c.classificacaoDfc : ""}</td>
    <td>${badgeTitular(c.titularidadeSugerida)}</td>
    <td>${c.status === "ATIVA" ? "Ativa" : "Inativa"}</td>
    <td class="acoes acoes-compactas">
      <button type="button" class="btn btn-sm" onclick="modalConta(${c.id})">Editar</button>
      ${analitica && patrimonial && c.status === "ATIVA" ? `<button type="button" class="btn btn-sm" onclick="modalSaldoInicial(${c.id})">Saldo inicial</button>` : ""}
      ${botaoRemover(c)}
    </td></tr>`;
}

/**
 * Conta nunca é apagada (PCF v1.3, cap. 4, item 5): analítica ativa mostra Inativar; inativa mostra sempre Reativar,
 * para nunca ficar travada.
 */
function botaoRemover(c) {
  if (c.status === "INATIVA") {
    return `<button type="button" class="btn btn-sm" onclick="reativarConta(${c.id})">Reativar</button>`;
  }
  return c.tipo === "ANALITICA"
    ? `<button type="button" class="btn btn-sm btn-danger-soft" onclick="inativarConta(${c.id})">Inativar</button>` : "";
}

function resumoConta(c) {
  return [["Código", escapeHtml(c.codigo)], ["Título", escapeHtml(c.titulo)],
    ["Tipo", c.tipo === "SINTETICA" ? "Sintética" : "Analítica"], ["Status", c.status === "ATIVA" ? "Ativa" : "Inativa"],
    ["Lançamentos", c.movimentada ? "Sim" : "Nenhum"]];
}

/**
 * Conta sem lançamento (nem saldo, orçamento ou contrato) pode trocar o código — e com ele classe, subgrupo e natureza;
 * com lançamento, só título e atributos. O backend confere a mesma regra.
 */
function modalConta(id) {
  const c = contas.find(x => x.id === id);
  const codigoTravado = c && (c.movimentada || c.tipo !== "ANALITICA");
  abrirModal({
    titulo: c ? `Editar conta ${c.codigo}` : "Nova conta analítica",
    corpo: `
      ${c ? `<p class="page-subtitle" style="margin-bottom:12px">${codigoTravado
        ? "Conta com lançamento (ou sintética): código, classe e natureza ficam travados para não quebrar o histórico."
        : "Conta sem lançamento: dá para corrigir o código; classe, subgrupo e natureza acompanham o novo código."}</p>` : ""}
      <div class="grid-2">
        <div class="form-group"><label>Código (C.G.S.CC)</label>
          <input class="form-control" id="mCodigo" value="${escapeHtml(c ? c.codigo : "")}" placeholder="Ex.: 3.4.2.03" ${codigoTravado ? "readonly" : ""} /></div>
        <div class="form-group"><label>Título</label>
          <input class="form-control" id="mTitulo" value="${escapeHtml(c ? c.titulo : "")}" /></div>
        <div class="form-group"><label>Classificação DFC</label>
          <select class="form-control" id="mDfc">${DFCS.map(d => `<option ${c && c.classificacaoDfc === d ? "selected" : ""}>${d}</option>`).join("")}</select></div>
        <div class="form-group"><label>Regime (informativo)</label>
          <select class="form-control" id="mRegime">${REGIMES.map(r => `<option value="${r}" ${c && c.regime === r ? "selected" : ""}>${r || "—"}</option>`).join("")}</select></div>
        <div class="form-group"><label>Titular sugerido nos lançamentos</label>
          <select class="form-control" id="mTitular"><option value="">—</option>${opcoesTitular(c && c.titularidadeSugerida)}</select></div>
        <div class="form-group"><label>Norma 3</label>
          <label style="font-weight:normal"><input type="checkbox" id="mVariavel" ${c && c.gastoVariavel ? "checked" : ""} />
            Gasto variável (consome o teto do mês; só despesas 3.x)</label></div>
      </div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" onclick="salvarConta(${c ? c.id : "null"})">Salvar</button>`
  });
}

async function salvarConta(id) {
  const body = {
    codigo: document.getElementById("mCodigo").value.trim(),
    titulo: document.getElementById("mTitulo").value.trim(),
    classificacaoDfc: document.getElementById("mDfc").value,
    regime: document.getElementById("mRegime").value || null,
    titularidadeSugerida: document.getElementById("mTitular").value || null,
    gastoVariavel: document.getElementById("mVariavel").checked
  };
  const ok = await tentar(() => id ? api(`/contas/${id}`, { method: "PUT", body }) : api("/contas", { method: "POST", body }));
  if (ok) { fecharModal(); toast("Conta salva."); render(); }
}

function modalSaldoInicial(id) {
  const c = contas.find(x => x.id === id);
  abrirModal({
    titulo: `Saldo inicial em 01/01/2027 — ${c.codigo}`,
    corpo: `
      <p class="page-subtitle" style="margin-bottom:12px">${escapeHtml(c.titulo)}. O valor entra no lançamento de abertura
        do titular escolhido, com contrapartida em 2.3.1.01.</p>
      <div class="grid-2">
        <div class="form-group"><label>Titular</label>
          <select class="form-control" id="mSaldoTitular">${opcoesTitular(c.titularidadeSugerida || "COMUM")}</select></div>
        <div class="form-group"><label>Saldo (R$)</label><input class="form-control" id="mSaldoValor" placeholder="0,00" /></div>
      </div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" onclick="salvarSaldoInicial(${id})">Salvar</button>`
  });
}

async function salvarSaldoInicial(id) {
  const body = {
    titularidade: document.getElementById("mSaldoTitular").value,
    valor: parseNumber(document.getElementById("mSaldoValor").value)
  };
  const ok = await tentar(async () => { await api(`/contas/${id}/saldo-inicial`, { method: "PUT", body }); return true; });
  if (ok) { fecharModal(); toast("Saldo inicial gravado no lançamento de abertura."); }
}

function inativarConta(id) {
  const c = contas.find(x => x.id === id);
  confirmarAcao({
    titulo: `Inativar conta ${c.codigo}`,
    resumo: resumoConta(c),
    aviso: "A conta sai das telas de lançamento e continua no Razão e nos demonstrativos. Conta patrimonial (classes 1 e 2) "
      + "precisa estar com saldo R$ 0,00. Dá para reativar depois.",
    rotulo: "Confirmar inativação",
    perigo: true,
    acao: async () => { await api(`/contas/${id}/inativar`, { method: "POST" }); toast("Conta inativada."); render(); }
  });
}

function reativarConta(id) {
  const c = contas.find(x => x.id === id);
  confirmarAcao({
    titulo: `Reativar conta ${c.codigo}`,
    resumo: resumoConta(c),
    aviso: "A conta volta a aparecer nas telas de lançamento.",
    rotulo: "Confirmar reativação",
    acao: async () => { await api(`/contas/${id}/reativar`, { method: "POST" }); toast("Conta reativada."); render(); }
  });
}

/* ------------------------------ Contratos ------------------------------ */

let contratos = [];

async function renderContratos() {
  const [avalanche, todos] = await Promise.all([
    api("/contratos/avalanche", { params: { referencia: hojeISO() } }),
    api("/contratos")
  ]);
  contratos = todos;
  const quitados = todos.filter(c => c.status === "QUITADO");
  document.getElementById("conteudo").innerHTML = `
    <div class="card">
      <div class="card-header"><h3 class="card-title">Ranking Método Avalanche — contratos ativos</h3>
        <button type="button" class="btn btn-sm btn-primary" onclick="modalContrato()">+ Novo contrato</button></div>
      ${tabelaContratos(avalanche.ativos, true)}
    </div>
    <div class="card"><div class="card-header"><h3 class="card-title">Carência futura</h3></div>
      ${tabelaContratos(avalanche.carenciaFutura, false)}</div>
    <div class="card"><div class="card-header"><h3 class="card-title">Passivos em atraso / acordo</h3></div>
      ${tabelaContratos(avalanche.emAtraso, false)}</div>
    ${quitados.length ? `<div class="card"><div class="card-header"><h3 class="card-title">Quitados</h3></div>${tabelaContratos(quitados, false)}</div>` : ""}`;
}

function tabelaContratos(lista, comRanking) {
  if (!lista.length) return `<p class="page-subtitle">Nenhum contrato.</p>`;
  return `<div class="table-wrap"><table>
    <thead><tr>${comRanking ? "<th>#</th>" : ""}<th>Credor</th><th>Contrato</th><th>Conta</th><th>Titular</th>
      <th class="num">Saldo atual</th><th class="num">Parcela</th><th class="num">Parcelas</th><th class="num">Taxa % a.m.</th><th>Status</th><th></th></tr></thead>
    <tbody>${lista.map((c, i) => `<tr>
      ${comRanking ? `<td>${i + 1}</td>` : ""}
      <td>${escapeHtml(c.credor)}${c.justificativaNorma1 ? ` <span class="badge badge-warning" title="${escapeHtml(c.justificativaNorma1)}">Norma 1</span>` : ""}</td>
      <td>${escapeHtml(c.numeroContrato)}</td><td>${escapeHtml(c.codigoConta)}</td><td>${badgeTitular(c.titularidade)}</td>
      <td class="num">${formatMoney(c.saldoAtual)}</td><td class="num">${formatMoney(c.valorParcela)}</td>
      <td class="num">${c.parcelasAVencer ?? ""}</td><td class="num">${c.taxaMensal ?? ""}</td>
      <td>${c.status}${c.inicioCarencia ? `<br><small>${formatDateBR(c.inicioCarencia)}</small>` : ""}</td>
      <td class="acoes">
        <button type="button" class="btn btn-sm" onclick="modalContrato(${c.id})">Editar</button>
        ${c.valorParcela > 0 ? `<button type="button" class="btn btn-sm btn-success" onclick="modalPagamento(${c.id})">Pagar parcela</button>` : ""}
        <button type="button" class="btn btn-sm" onclick="modalAjuste(${c.id})">Ajuste / Acordo</button>
      </td></tr>`).join("")}</tbody></table></div>`;
}

function contasDePassivo() {
  return contas.filter(c => c.tipo === "ANALITICA" && c.status === "ATIVA" && (c.codigo.startsWith("2.1.") || c.codigo.startsWith("2.2.")));
}

function contasDeDisponibilidade() {
  return contas.filter(c => c.tipo === "ANALITICA" && c.status === "ATIVA" && c.codigo.startsWith("1.1."));
}

/** Empréstimo cai numa disponibilidade (1.1); compra parcelada, na despesa comprada (3.x). */
function contasDeContrapartida() {
  return contas.filter(c => c.tipo === "ANALITICA" && c.status === "ATIVA" && (c.codigo.startsWith("1.1.") || c.codigo.startsWith("3.")));
}

function modalContrato(id) {
  const c = contratos.find(x => x.id === id);
  abrirModal({
    titulo: c ? `Editar contrato — ${c.credor}` : "Novo contrato de passivo",
    corpo: `
      <div class="grid-2">
        <div class="form-group"><label>Credor</label><input class="form-control" id="mCredor" value="${escapeHtml(c ? c.credor : "")}" /></div>
        <div class="form-group"><label>Nº do contrato</label><input class="form-control" id="mNumero" value="${escapeHtml(c ? c.numeroContrato : "")}" /></div>
        <div class="form-group"><label>Conta contábil</label><select class="form-control" id="mConta"${c ? " disabled title='A conta só muda por Ajuste/Acordo → Reclassificação'" : ""}>${opcoesConta(contasDePassivo(), c && c.contaId)}</select></div>
        <div class="form-group"><label>Titular</label><select class="form-control" id="mTitular">${opcoesTitular(c ? c.titularidade : "RAFAEL")}</select></div>
        <div class="form-group"><label>Saldo devedor inicial (R$)</label>
          <input class="form-control" id="mSaldo" value="${c ? c.saldoDevedorInicial : ""}" ${c ? "readonly title='Depois de criado, o saldo só muda por pagamento ou Ajuste/Acordo'" : ""} /></div>
        <div class="form-group"><label>Valor da parcela (R$)</label><input class="form-control" id="mParcela" value="${c ? c.valorParcela ?? "" : ""}" /></div>
        <div class="form-group"><label>Parcelas a vencer</label><input class="form-control" id="mParcelas" type="number" value="${c ? c.parcelasAVencer ?? "" : ""}" /></div>
        <div class="form-group"><label>Taxa / CET (% a.m.)</label><input class="form-control" id="mTaxa" value="${c ? c.taxaMensal ?? "" : ""}" /></div>
        <div class="form-group"><label>Início / carência</label><input class="form-control" id="mCarencia" type="date" value="${c && c.inicioCarencia ? c.inicioCarencia : ""}" /></div>
        <div class="form-group"><label>Status</label><select class="form-control" id="mStatus">${STATUS_CONTRATO.map(s => `<option ${c && c.status === s ? "selected" : ""}>${s}</option>`).join("")}</select></div>
        <div class="form-group"><label><input type="checkbox" id="mFolha" ${c && c.descontoEmFolha ? "checked" : ""} /> Parcela descontada em folha (paga pela 1.1.3.01)</label></div>
        ${c ? "" : `
        <div class="form-group"><label>Data da contratação</label><input class="form-control" id="mData" type="date" value="${hojeISO()}" /></div>
        <div class="form-group"><label>Justificativa (Norma 1 — empréstimo novo, ou compra no cartão cuja parcela não cabe no teto do mês)</label><input class="form-control" id="mJustificativa" /></div>
        <div class="form-group"><label>Contrapartida (contrato após 01/01/2027): conta que recebe o dinheiro ou despesa da compra</label><select class="form-control" id="mContrapartida"><option value="">—</option>${opcoesConta(contasDeContrapartida())}</select></div>`}
      </div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" onclick="salvarContrato(${c ? c.id : "null"})">Salvar</button>`
  });
}

async function salvarContrato(id) {
  const v = campo => document.getElementById(campo) ? document.getElementById(campo).value : null;
  const saldo = parseNumber(v("mSaldo"));
  const body = {
    credor: v("mCredor"), numeroContrato: v("mNumero"), contaId: Number(v("mConta")), titularidade: v("mTitular"),
    valorOriginal: saldo, saldoDevedorInicial: saldo, valorParcela: parseNumber(v("mParcela")),
    parcelasAVencer: v("mParcelas") ? Number(v("mParcelas")) : null, taxaMensal: parseNumber(v("mTaxa")),
    inicioCarencia: v("mCarencia") || null, status: v("mStatus"),
    dataContratacao: v("mData") || null, justificativaNorma1: v("mJustificativa") || null,
    contaContrapartidaId: v("mContrapartida") ? Number(v("mContrapartida")) : null,
    descontoEmFolha: document.getElementById("mFolha").checked
  };
  const ok = await tentar(() => id ? api(`/contratos/${id}`, { method: "PUT", body }) : api("/contratos", { method: "POST", body }));
  if (ok) { fecharModal(); toast("Contrato salvo."); render(); }
}

async function modalPagamento(id) {
  const c = contratos.find(x => x.id === id);
  const data = hojeISO();
  const sugestao = await tentar(() => api(`/contratos/${id}/pagamentos/sugestao`, { params: { data } }));
  if (!sugestao) return;
  contas = await api("/contas"); // a sugestão pode ter criado 1.1.3.01 (folha de pagamento)
  abrirModal({
    titulo: `Pagar parcela — ${c.credor}`,
    corpo: `
      <p class="page-subtitle" style="margin-bottom:12px">Juros sugeridos = saldo atual ${formatMoney(c.saldoAtual)} × ${c.taxaMensal}% a.m.
        Ajuste os valores conforme o extrato do banco.</p>
      <div class="grid-2">
        <div class="form-group"><label>Data</label><input class="form-control" type="date" id="mPagData" value="${data}" /></div>
        <div class="form-group"><label>Pago com a conta</label><select class="form-control" id="mPagConta">${opcoesConta(contasDeDisponibilidade(), sugestao.contaPagamentoId)}</select></div>
        <div class="form-group"><label>Juros (D 3.5.1.01)</label><input class="form-control" id="mPagJuros" value="${sugestao.juros}" /></div>
        <div class="form-group"><label>Amortização do principal (D ${escapeHtml(c.codigoConta)})</label><input class="form-control" id="mPagAmort" value="${sugestao.amortizacao}" /></div>
      </div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-success" onclick="pagar(${id})">Registrar pagamento</button>`
  });
}

async function pagar(id) {
  const body = {
    data: document.getElementById("mPagData").value,
    contaPagamentoId: Number(document.getElementById("mPagConta").value),
    juros: parseNumber(document.getElementById("mPagJuros").value),
    amortizacao: parseNumber(document.getElementById("mPagAmort").value)
  };
  const ok = await tentar(() => api(`/contratos/${id}/pagamentos`, { method: "POST", body }));
  if (ok) { fecharModal(); toast("Pagamento lançado."); render(); }
}

function modalAjuste(id) {
  const c = contratos.find(x => x.id === id);
  abrirModal({
    titulo: `Ajuste de saldo / acordo — ${c.credor}`,
    corpo: `
      <p class="page-subtitle" style="margin-bottom:12px">Saldo atual: ${formatMoney(c.saldoAtual)}. Todo ajuste gera um lançamento contábil.</p>
      <div class="grid-2">
        <div class="form-group"><label>Tipo</label>
          <select class="form-control" id="mAjTipo">
            <option value="JUROS_INCORPORADOS">Juros/encargos incorporados (aumenta a dívida)</option>
            <option value="DESAGIO">Deságio em acordo (reduz a dívida, C 4.3.2.01)</option>
            <option value="RECLASSIFICACAO">Reclassificar para outra conta</option>
          </select></div>
        <div class="form-group"><label>Data</label><input class="form-control" type="date" id="mAjData" value="${hojeISO()}" /></div>
        <div class="form-group"><label>Valor (juros ou deságio)</label><input class="form-control" id="mAjValor" /></div>
        <div class="form-group"><label>Conta destino (reclassificação)</label><select class="form-control" id="mAjConta">${opcoesConta(contasDePassivo(), c.contaId)}</select></div>
        <div class="form-group" style="grid-column:1/-1"><label>Motivo</label><input class="form-control" id="mAjMotivo" /></div>
      </div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" onclick="ajustar(${id})">Lançar ajuste</button>`
  });
}

async function ajustar(id) {
  const tipo = document.getElementById("mAjTipo").value;
  const body = {
    tipo, data: document.getElementById("mAjData").value,
    valor: tipo === "RECLASSIFICACAO" ? null : parseNumber(document.getElementById("mAjValor").value),
    contaDestinoId: tipo === "RECLASSIFICACAO" ? Number(document.getElementById("mAjConta").value) : null,
    motivo: document.getElementById("mAjMotivo").value
  };
  const ok = await tentar(() => api(`/contratos/${id}/ajustes`, { method: "POST", body }));
  if (ok) { fecharModal(); toast("Ajuste lançado."); render(); }
}

tentar(render);
