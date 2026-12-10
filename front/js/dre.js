/* DRE (aba de Relatórios): receitas (VPA) − despesas (VPD) por mês, trimestre ou ano, com o acumulado no ano. */

const MESES_DRE = ["Janeiro", "Fevereiro", "Março", "Abril", "Maio", "Junho", "Julho", "Agosto", "Setembro",
  "Outubro", "Novembro", "Dezembro"];

/** Opções do período conforme a periodicidade, mantendo o mês/trimestre da data de hoje. */
function opcoesPeriodoDre(periodicidade) {
  const mes = Number(hojeISO().slice(5, 7));
  if (periodicidade === "MES") {
    return MESES_DRE.map((m, i) => `<option value="${i + 1}" ${i + 1 === mes ? "selected" : ""}>${m}</option>`).join("");
  }
  if (periodicidade === "TRIMESTRE") {
    const tri = Math.ceil(mes / 3);
    return [1, 2, 3, 4].map(t => `<option value="${t}" ${t === tri ? "selected" : ""}>${t}º trimestre</option>`).join("");
  }
  return "";
}

function ajustarPeriodoDre() {
  const periodicidade = document.getElementById("fPeriodicidade").value;
  document.getElementById("fPeriodo").innerHTML = opcoesPeriodoDre(periodicidade);
  document.getElementById("grupoPeriodo").style.display = periodicidade === "ANO" ? "none" : "";
}

function rotuloPeriodoDre(d) {
  if (d.periodicidade === "MES") return `${MESES_DRE[d.periodo - 1]}/${d.ano}`;
  if (d.periodicidade === "TRIMESTRE") return `${d.periodo}º trimestre/${d.ano}`;
  return `Exercício ${d.ano}`;
}

async function renderDre(saida) {
  const params = {
    periodicidade: document.getElementById("fPeriodicidade").value,
    ano: document.getElementById("fAno").value,
    periodo: document.getElementById("fPeriodo").value,
    titularidade: document.getElementById("fTitular").value
  };
  const d = await tentar(() => api("/relatorios/dre", { params }));
  if (!d) return;
  const anual = d.periodicidade === "ANO";
  const linha = l => `<tr class="${l.nivel === 1 ? "row-total" : ""}">
    <td class="nivel-${l.nivel}">${escapeHtml(l.referencia)}</td>
    <td class="nivel-${l.nivel}">${l.nivel === 1 ? `<strong>${escapeHtml(l.titulo)}</strong>` : escapeHtml(l.titulo)}</td>
    <td><small>${escapeHtml(l.codigoConta)}</small></td>
    <td class="num">${formatMoney(l.valor)}</td>${anual ? "" : `<td class="num">${formatMoney(l.acumulado)}</td>`}</tr>`;
  const cor = v => Number(v) < 0 ? ` style="color:var(--danger-text)"` : "";
  const total = (rotulo, v, a) => `<tr class="row-total"><td colspan="3">${rotulo}</td>
    <td class="num"${cor(v)}>${formatMoney(v)}</td>${anual ? "" : `<td class="num"${cor(a)}>${formatMoney(a)}</td>`}</tr>`;
  saida.innerHTML = `<div class="card">
    <div class="card-header"><h3 class="card-title">DRE — ${rotuloPeriodoDre(d)} — ${params.titularidade}</h3>
      <span class="badge ${Number(d.resultado) >= 0 ? "badge-success" : "badge-danger"}">${Number(d.resultado) >= 0 ? "SUPERÁVIT" : "DÉFICIT"} ${formatMoney(d.resultado)}</span></div>
    <p class="page-subtitle" style="margin-bottom:12px">${formatDateBR(d.inicio)} a ${formatDateBR(d.fim)}.
      Receitas e despesas pela data de competência; estornos já descontados.</p>
    <div class="table-wrap"><table>
      <thead><tr><th>Ref.</th><th>Descrição</th><th>Conta</th><th class="num">${anual ? "Exercício" : "Período"}</th>${anual ? "" : `<th class="num">Acumulado no ano</th>`}</tr></thead>
      <tbody>${d.linhas.map(linha).join("") || `<tr><td colspan="5">Sem receitas nem despesas no período.</td></tr>`}</tbody>
      <tfoot>
        ${total("Total das receitas (1)", d.totalReceitas, d.totalReceitasAcumulado)}
        ${total("Total das despesas (2)", d.totalDespesas, d.totalDespesasAcumulado)}
        ${total("3. RESULTADO DO PERÍODO (1 − 2)", d.resultado, d.resultadoAcumulado)}
      </tfoot>
    </table></div></div>`;
}
