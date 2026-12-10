/* Fechamento mensal (aba de Relatórios): fecha os meses em ordem e reabre o último com justificativa. */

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
      <div class="card-header"><h3 class="card-title">Fechamento mensal</h3></div>
      <p class="page-subtitle" style="margin-bottom:12px">Mês fechado não aceita lançar, editar nem excluir. Corrija por
        <strong>estorno</strong> num mês aberto (botão Estornar na tela de Lançamentos) ou reabra o último mês fechado
        com justificativa. Para fechar, a conta transitória da folha (1.1.3.01) precisa terminar o mês zerada.</p>
      <div class="kpi-grid">
        <div class="kpi-card"><div class="kpi-label">Meses fechados</div>
          <div class="kpi-value">${p.fechados.length}</div>
          <div class="kpi-sub">${p.fechados.map(rotuloMes).join(", ") || "nenhum"}</div></div>
        <div class="kpi-card"><div class="kpi-label">Próximo a fechar</div>
          <div class="kpi-value">${rotuloMes(proximo)}</div>
          <div class="kpi-sub"><button type="button" class="btn btn-sm btn-primary" onclick="fecharMes('${proximo}')">Fechar ${rotuloMes(proximo)}</button></div></div>
        <div class="kpi-card"><div class="kpi-label">Reabrir</div>
          <div class="kpi-value">${ultimo ? rotuloMes(ultimo) : "—"}</div>
          <div class="kpi-sub">${ultimo ? `<button type="button" class="btn btn-sm" onclick="modalReabrir('${ultimo}')">Reabrir ${rotuloMes(ultimo)}</button>` : "nenhum mês fechado"}</div></div>
      </div>
      <h4 style="margin:12px 0 8px">Histórico</h4>
      <div class="table-wrap"><table>
        <thead><tr><th>Quando</th><th>Mês</th><th>Ação</th><th>Justificativa</th></tr></thead>
        <tbody>${p.historico.map(h => `<tr><td>${formatDateBR(h.registradoEm)} ${h.registradoEm.slice(11, 16)}</td>
          <td>${rotuloMes(h.competencia)}</td>
          <td><span class="badge ${h.acao === "FECHAMENTO" ? "badge-success" : "badge-warning"}">${h.acao === "FECHAMENTO" ? "Fechamento" : "Reabertura"}</span></td>
          <td>${escapeHtml(h.justificativa || "")}</td></tr>`).join("")
          || `<tr><td colspan="4"><small>Nenhum mês fechado ainda.</small></td></tr>`}</tbody>
      </table></div>
    </div>`;
}

async function fecharMes(mes) {
  const ok = await tentar(() => api(`/periodos/${mes}/fechar`, { method: "POST" }));
  if (ok) { toast(`Mês ${rotuloMes(mes)} fechado.`); renderFechamento(document.getElementById("saida")); }
}

function modalReabrir(mes) {
  abrirModal({
    titulo: `Reabrir ${rotuloMes(mes)}`,
    corpo: `<p class="page-subtitle" style="margin-bottom:12px">A reabertura fica registrada no histórico. Depois de corrigir, feche o mês de novo.</p>
      <div class="form-group"><label>Justificativa</label><input class="form-control" id="mJustificativa" /></div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" onclick="reabrirMes('${mes}')">Reabrir</button>`
  });
}

async function reabrirMes(mes) {
  const body = { justificativa: document.getElementById("mJustificativa").value.trim() };
  const ok = await tentar(() => api(`/periodos/${mes}/reabrir`, { method: "POST", body }));
  if (ok) { fecharModal(); toast(`Mês ${rotuloMes(mes)} reaberto.`); renderFechamento(document.getElementById("saida")); }
}
