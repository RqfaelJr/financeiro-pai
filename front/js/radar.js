/* Radar M/M+1/M+2 no painel: caixa livre projetado, semáforo, corte sugerido, Receita Ideal e simulador (sem gravar). */

let radar = null;

const ROTULO_SEMAFORO = { VERDE: "🟢 VERDE", AMARELO: "🟡 AMARELO", VERMELHO: "🔴 VERMELHO" };
const CLASSE_SEMAFORO = { VERDE: "badge-success", AMARELO: "badge-warning", VERMELHO: "badge-danger" };

function rotuloMesRadar(mes) {
  const [a, m] = mes.split("-");
  return `${["jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"][Number(m) - 1]}/${a}`;
}

function semaforoDe(saldo, colchao) {
  return saldo < 0 ? "VERMELHO" : saldo < colchao ? "AMARELO" : "VERDE";
}

async function renderRadar(destino) {
  radar = await tentar(() => api("/painel/radar", { params: { data: hojeISO() } }));
  if (!radar) return;
  const r = radar;
  destino.innerHTML = `
    <div class="card">
      <div class="card-header"><h3 class="card-title">Radar de cortes — ${r.meses.map(m => rotuloMesRadar(m.mes)).join(", ")}</h3>
        <span class="badge ${CLASSE_SEMAFORO[r.semaforo]}">${ROTULO_SEMAFORO[r.semaforo]}</span></div>
      <p class="page-subtitle" style="margin-bottom:12px">Caixa livre (contas 1.1.1, sem o VA) no início de ${rotuloMesRadar(r.meses[0].mes)}:
        <strong>${formatMoney(r.saldoInicial)}</strong>. No mês corrente vale o maior entre previsto e realizado; nos seguintes, o orçamento.
        Amarelo abaixo de ${formatMoney(r.colchao)} (um mês de parcelas).</p>
      ${Number(r.atrasados) > 0 ? `<div class="alert-box alert-danger"><strong>Dívidas em atraso / acordo:</strong>
        ${formatMoney(r.atrasados)} fora da projeção (Cooperforte, PicPay, Novaverde…). Acordo à vista só com recurso extraordinário.</div>` : ""}
      ${r.avisos.map(a => `<div class="alert-box alert-info">${escapeHtml(a)}</div>`).join("")}
      <div class="table-wrap"><table>
        <thead><tr><th>Mês</th><th class="num">Receitas</th><th class="num">Despesas e aportes</th><th class="num">Parcelas</th>
          <th class="num">Resultado</th><th class="num">Saldo projetado</th><th class="num" id="thSimulado" style="display:none">Simulado</th></tr></thead>
        <tbody>${r.meses.map((m, i) => `<tr>
          <td>${rotuloMesRadar(m.mes)} <small>${m.base === "PREVISTO" ? "previsto" : "máx(previsto, realizado)"}</small></td>
          <td class="num">${formatMoney(m.receitas)}</td><td class="num">${formatMoney(m.despesas)}</td>
          <td class="num">${formatMoney(m.parcelas)}</td>
          <td class="num"${Number(m.fluxo) < 0 ? ` style="color:var(--danger-text)"` : ""}>${formatMoney(m.fluxo)}</td>
          <td class="num"${Number(m.saldoFinal) < 0 ? ` style="color:var(--danger-text)"` : ""}><strong>${formatMoney(m.saldoFinal)}</strong></td>
          <td class="num simulado" data-mes="${i}" style="display:none"></td></tr>`).join("")}</tbody>
      </table></div>
      <div class="kpi-grid" style="margin-top:12px">
        <div class="kpi-card"><div class="kpi-label">Déficit do trimestre</div><div class="kpi-value ${Number(r.deficitTrimestral) > 0 ? "negative" : ""}">${formatMoney(r.deficitTrimestral)}</div></div>
        <div class="kpi-card"><div class="kpi-label">Corte mensal sugerido</div><div class="kpi-value">${formatMoney(r.corteMensalSugerido)}</div>
          <div class="kpi-sub">|déficit| ÷ 3, em gastos não contratuais</div></div>
        <div class="kpi-card"><div class="kpi-label">Receita Ideal</div><div class="kpi-value" id="receitaIdeal">—</div>
          <div class="kpi-sub"><button type="button" class="btn btn-sm" onclick="mostrarReceitaIdeal()">Calcular Receita Ideal</button></div></div>
      </div>
      <h4 style="margin:12px 0 8px">Simulador (não grava nada)</h4>
      <div class="filters-row">
        <div class="form-group"><label>Corte mensal em gastos não contratuais (R$)</label><input class="form-control" id="simCorte" value="0,00" /></div>
        <div class="form-group"><label>Receita extra mensal (R$)</label><input class="form-control" id="simReceita" value="0,00" /></div>
        <div class="form-group"><label>&nbsp;</label><button type="button" class="btn" onclick="aplicarCorteSugerido()">Usar corte sugerido</button></div>
        <div class="form-group"><label>&nbsp;</label><div id="simResultado"></div></div>
      </div>
    </div>`;
  ["simCorte", "simReceita"].forEach(id => document.getElementById(id).addEventListener("input", simular));
}

function mostrarReceitaIdeal() {
  const r = radar;
  const falta = Number(r.receitaIdeal) - Number(r.receitaPrevistaMedia);
  document.getElementById("receitaIdeal").innerHTML = `${formatMoney(r.receitaIdeal)}<div class="kpi-sub">
    média prevista ${formatMoney(r.receitaPrevistaMedia)}${falta > 0 ? ` — faltam ${formatMoney(falta)}/mês` : " — já fecha o trimestre"}</div>`;
}

function aplicarCorteSugerido() {
  document.getElementById("simCorte").value = Number(radar.corteMensalSugerido).toFixed(2).replace(".", ",");
  simular();
}

/** Corte e receita extra valem nos três meses; o semáforo usa o mesmo colchão do backend. */
function simular() {
  const ajuste = parseNumber(document.getElementById("simCorte").value) + parseNumber(document.getElementById("simReceita").value);
  const celulas = document.querySelectorAll("td.simulado");
  document.getElementById("thSimulado").style.display = ajuste ? "" : "none";
  let saldo = Number(radar.saldoInicial);
  radar.meses.forEach((m, i) => {
    saldo += Number(m.fluxo) + ajuste;
    celulas[i].style.display = ajuste ? "" : "none";
    celulas[i].innerHTML = `<strong${saldo < 0 ? ` style="color:var(--danger-text)"` : ""}>${formatMoney(saldo)}</strong>`;
  });
  const s = semaforoDe(saldo, Number(radar.colchao));
  document.getElementById("simResultado").innerHTML = ajuste
    ? `<span class="badge ${CLASSE_SEMAFORO[s]}">Simulado: ${ROTULO_SEMAFORO[s]} — saldo final ${formatMoney(saldo)}</span>` : "";
}
