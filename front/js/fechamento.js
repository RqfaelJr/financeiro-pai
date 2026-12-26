/* Fechamento mensal (aba de Relatórios): Modal de Fechamento em 3 etapas (pré-validação, conciliação e protocolo),
   meses fechados em ordem e reabertura do último com justificativa. */

const PRIMEIRO_MES = "2027-01";

function rotuloMes(mes) {
  const [a, m] = mes.split("-");
  return `${m}/${a}`;
}

function mesSeguinte(mes) {
  const [a, m] = mes.split("-").map(Number);
  return m === 12 ? `${a + 1}-01` : `${a}-${String(m + 1).padStart(2, "0")}`;
}

async function renderFechamento(saida) {
  const p = await tentar(() => api("/periodos"));
  if (!p) return;
  const ultimo = p.fechados[p.fechados.length - 1];
  const proximo = ultimo ? mesSeguinte(ultimo) : PRIMEIRO_MES;
  saida.innerHTML = `
    <div class="card">
      <div class="card-header"><h3 class="card-title">Fechamento mensal ${ajuda(
        "A transitória 1.1.3.01 (Folha de Pagamento a Liquidar) precisa terminar o mês em R$ 0,00. Se sobrar valor, falta "
        + "conciliar algum desconto da folha ou recebimento.")}</h3></div>
      <p class="page-subtitle" style="margin-bottom:12px">Mês fechado não aceita lançar, editar nem excluir. Corrija por
        <strong>estorno</strong> num mês aberto (botão Estornar na tela de Lançamentos) ou reabra o último mês fechado
        com justificativa. O fechamento passa por pré-validação (transitória 1.1.3.01 zerada e demonstrativos equilibrados),
        conciliação com o extrato e gera um protocolo de auditoria.</p>
      <div class="kpi-grid">
        <div class="kpi-card"><div class="kpi-label">Meses fechados</div>
          <div class="kpi-value">${p.fechados.length}</div>
          <div class="kpi-sub">${p.fechados.map(rotuloMes).join(", ") || "nenhum"}</div></div>
        <div class="kpi-card"><div class="kpi-label">Próximo a fechar</div>
          <div class="kpi-value">${rotuloMes(proximo)}</div>
          <div class="kpi-sub"><button type="button" class="btn btn-sm btn-primary" onclick="modalFechamento('${proximo}')">Fechar ${rotuloMes(proximo)}</button></div></div>
        <div class="kpi-card"><div class="kpi-label">Reabrir</div>
          <div class="kpi-value">${ultimo ? rotuloMes(ultimo) : "—"}</div>
          <div class="kpi-sub">${ultimo ? `<button type="button" class="btn btn-sm" onclick="modalReabrir('${ultimo}')">Reabrir ${rotuloMes(ultimo)}</button>` : "nenhum mês fechado"}</div></div>
      </div>
      <h4 style="margin:12px 0 8px">Histórico</h4>
      <div class="table-wrap"><table>
        <thead><tr><th>Quando</th><th>Mês</th><th>Ação</th><th>Protocolo</th><th>Justificativa</th></tr></thead>
        <tbody>${p.historico.map(h => `<tr><td>${formatDateBR(h.registradoEm)} ${h.registradoEm.slice(11, 16)}</td>
          <td>${rotuloMes(h.competencia)}</td>
          <td><span class="badge ${h.acao === "FECHAMENTO" ? "badge-success" : "badge-warning"}">${h.acao === "FECHAMENTO" ? "Fechamento" : "Reabertura"}</span></td>
          <td>${h.protocolo ? `<code>${escapeHtml(h.protocolo)}</code>`
            : h.protocoloAnterior ? `<small>reabriu</small> <code>${escapeHtml(h.protocoloAnterior)}</code>` : ""}</td>
          <td>${escapeHtml(h.justificativa || "")}</td></tr>`).join("")
          || `<tr><td colspan="5"><small>Nenhum mês fechado ainda.</small></td></tr>`}</tbody>
      </table></div>
    </div>`;
}

/* ------------------------- Modal de Fechamento ------------------------- */

let preValidacao = null;

function etapasFechamento(atual) {
  const nomes = ["Pré-validação", "Conciliação", "Protocolo"];
  return `<div class="etapas-fechamento">${nomes.map((n, i) =>
    `<span class="etapa ${i + 1 === atual ? "etapa-atual" : i + 1 < atual ? "etapa-feita" : ""}">${i + 1}. ${n}</span>`).join("")}</div>`;
}

function itemVerificacao(v, alerta) {
  const icone = v.ok ? "✓" : alerta ? "⚠" : "✗";
  const classe = v.ok ? "verif-ok" : alerta ? "verif-alerta" : "verif-erro";
  return `<li class="${classe}"><span class="verif-icone">${icone}</span> ${escapeHtml(v.descricao)}
    ${v.detalhe ? `<br /><small>${escapeHtml(v.detalhe)}</small>` : ""}</li>`;
}

/** Etapa 1: pré-validação automática; bloqueios travam o avanço, alertas só avisam. */
async function modalFechamento(mes) {
  preValidacao = await tentar(() => api(`/periodos/${mes}/pre-validacao`));
  if (!preValidacao) return;
  const v = preValidacao;
  const alertasPendentes = v.alertas.filter(a => !a.ok).length;
  abrirModal({
    titulo: `Fechar ${rotuloMes(mes)}`,
    corpo: `${etapasFechamento(1)}
      <h4>Validações obrigatórias</h4>
      <ul class="lista-verificacao">${v.bloqueios.map(b => itemVerificacao(b, false)).join("")}</ul>
      <h4 style="margin-top:12px">Alertas</h4>
      <ul class="lista-verificacao">${v.alertas.map(a => itemVerificacao(a, true)).join("")}</ul>
      <p class="page-subtitle" style="margin-top:12px">${v.podeFechar
        ? (alertasPendentes ? "Os alertas não impedem o fechamento, mas confira antes de seguir." : "Tudo certo para a conciliação.")
        : "Corrija os itens marcados com ✗ antes de fechar o mês (estorno ou lançamento em falta)."}</p>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
      <button type="button" class="btn btn-primary" ${v.podeFechar ? "" : "disabled title=\"Corrija as validações marcadas com ✗ para avançar\""} onclick="etapaConciliacao('${mes}')">Avançar</button>`
  });
}

/** Etapa 2: resumo do mês e as duas conferências obrigatórias. */
function etapaConciliacao(mes) {
  const r = preValidacao.resumo;
  const linha = (rotulo, valor) => `<tr><td>${rotulo}</td><td class="num">${formatMoney(valor)}</td></tr>`;
  abrirModal({
    titulo: `Fechar ${rotuloMes(mes)}`,
    corpo: `${etapasFechamento(2)}
      <div class="table-wrap"><table><tbody>
        ${linha("Saldo 1.1.1.01 — Banco do Brasil no fim do mês", r.saldoBanco)}
        ${linha("Saldo 1.1.2.01 — Cartão Vale Alimentação", r.saldoVa)}
        ${linha("Passivo total no fim do mês", r.passivoTotal)}
        ${linha("Receitas do mês (DRE)", r.receitas)}
        ${linha("Despesas do mês (DRE)", r.despesas)}
        ${linha("Resultado do mês (DRE)", r.resultado)}
        <tr><td>Lançamentos no mês</td><td class="num">${r.totalLancamentos}</td></tr>
        ${linha("Parcelas contratuais pagas (BO 4.1)", r.parcelas)}
        ${linha(`Gastos variáveis (teto ${formatMoney(r.tetoVariavel)})`, r.consumidoVariavel)}
      </tbody></table></div>
      <label class="check-conciliacao"><input type="checkbox" id="chkBanco" onchange="liberarFechamento()" />
        Conferi o saldo da 1.1.1.01 (${formatMoney(r.saldoBanco)}) com o extrato do Banco do Brasil.</label>
      <label class="check-conciliacao"><input type="checkbox" id="chkParcelas" onchange="liberarFechamento()" />
        Conferi as parcelas e as faturas do mês com os extratos e contratos.</label>`,
    rodape: `<button type="button" class="btn" onclick="modalFechamento('${mes}')">Voltar</button>
      <button type="button" class="btn btn-primary" id="btnConfirmarFechamento" disabled onclick="confirmarFechamento('${mes}')">Confirmar fechamento</button>`
  });
}

function liberarFechamento() {
  document.getElementById("btnConfirmarFechamento").disabled =
    !(document.getElementById("chkBanco").checked && document.getElementById("chkParcelas").checked);
}

/** Etapa 3: fecha (o backend refaz as validações) e mostra o protocolo de auditoria. */
async function confirmarFechamento(mes) {
  const body = {
    saldoBancoConferido: document.getElementById("chkBanco").checked,
    parcelasConferidas: document.getElementById("chkParcelas").checked
  };
  document.getElementById("btnConfirmarFechamento").disabled = true;
  const r = await tentar(() => api(`/periodos/${mes}/fechar`, { method: "POST", body }));
  if (!r) { liberarFechamento(); return; }
  abrirModal({
    titulo: `${rotuloMes(mes)} fechado`,
    corpo: `${etapasFechamento(3)}
      <p>Mês fechado. Protocolo de auditoria:</p>
      <p class="protocolo-fechamento">${escapeHtml(r.protocolo)}</p>
      <p class="page-subtitle">O protocolo fica no histórico abaixo e sai no Pacote de Auditoria (fechamentos.csv).
        Para corrigir, use estorno num mês aberto ou reabra o mês com justificativa.</p>
      ${r.backup.ok
        ? `<p class="verif-ok"><span class="verif-icone">✓</span> Backup gerado: <code>${escapeHtml(r.backup.arquivo.nome)}</code></p>`
        : `<p class="verif-alerta"><span class="verif-icone">⚠</span> Backup automático falhou: ${escapeHtml(r.backup.mensagem)}.
            Faça um backup manual em Importação / Exportação.</p>`}`
  });
  renderFechamento(document.getElementById("saida"));
}

function modalReabrir(mes) {
  abrirModal({
    titulo: `Reabrir ${rotuloMes(mes)}`,
    corpo: `<p class="page-subtitle" style="margin-bottom:12px">A reabertura fica registrada no histórico junto com o
        protocolo do fechamento desfeito. Depois de corrigir, feche o mês de novo: sai um protocolo novo.</p>
      <div class="form-group"><label>Justificativa (mínimo de 15 caracteres)</label>
        <input class="form-control" id="mJustificativa" oninput="contarJustificativa()" />
        <small id="contadorJustificativa">0/15</small></div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" id="btnReabrir" disabled onclick="reabrirMes('${mes}')">Reabrir</button>`
  });
}

function contarJustificativa() {
  const n = document.getElementById("mJustificativa").value.trim().length;
  document.getElementById("contadorJustificativa").textContent = `${n}/15`;
  document.getElementById("btnReabrir").disabled = n < 15;
}

async function reabrirMes(mes) {
  const body = { justificativa: document.getElementById("mJustificativa").value.trim() };
  const ok = await tentar(() => api(`/periodos/${mes}/reabrir`, { method: "POST", body }));
  if (ok) { fecharModal(); toast(`Mês ${rotuloMes(mes)} reaberto.`); renderFechamento(document.getElementById("saida")); }
}
