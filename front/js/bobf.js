/* BO e BF (abas de Relatórios), no layout MCASP das abas BO_Balanco_Orcamentario e BF_Balanco_Financeiro da planilha. */

function paramsPeriodicos() {
  return {
    periodicidade: document.getElementById("fPeriodicidade").value,
    ano: document.getElementById("fAno").value,
    periodo: document.getElementById("fPeriodo").value,
    titularidade: document.getElementById("fTitular").value
  };
}

function percentual(v) {
  return v === null || v === undefined ? "—" : `${(Number(v) * 100).toFixed(1).replace(".", ",")}%`;
}

function linhaHierarquica(l, colunas, destaque) {
  const forte = l.nivel === 1 || destaque;
  return `<tr class="${forte ? "row-total" : ""}">
    <td class="nivel-${l.nivel}">${forte ? `<strong>${escapeHtml(l.titulo)}</strong>` : escapeHtml(l.titulo)}</td>
    ${colunas.map(c => `<td class="num">${formatMoney(l[c])}</td>`).join("")}</tr>`;
}

async function renderBo(saida) {
  const params = paramsPeriodicos();
  const d = await tentar(() => api("/relatorios/bo", { params }));
  if (!d) return;
  const rec = ["previsaoInicial", "previsaoAtualizada", "realizada", "saldo"];
  const desp = ["dotacaoInicial", "dotacaoAtualizada", "empenhada", "liquidada", "paga", "saldo"];
  const resultado = Number(d.indicadores.resultadoPeriodo);
  const ind = d.indicadores;
  saida.innerHTML = `<div class="card">
    <div class="card-header"><h3 class="card-title">Balanço Orçamentário — ${rotuloPeriodoDre(d)} — ${params.titularidade}</h3>
      ${selo(d.balanceado, "BALANCEADO ✓", "DESBALANCEADO")}</div>
    <p class="page-subtitle" style="margin-bottom:12px">${formatDateBR(d.inicio)} a ${formatDateBR(d.fim)}.
      Previsão e dotação do orçamento (inicial = sem as alterações orçamentárias); realizado pela data de competência.
      Parcelas de dívida entram cheias (juros + amortização) na 4.1; VA fora.</p>
    <h4>Quadro I — Receitas orçamentárias</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Especificação</th><th class="num">Previsão inicial</th><th class="num">Previsão atualizada</th>
        <th class="num">Realizada</th><th class="num">Saldo a realizar</th></tr></thead>
      <tbody>${d.receitas.map(l => linhaHierarquica(l, rec)).join("")}</tbody>
      <tfoot>${[d.totalReceitas, d.deficit, d.totalGeralReceitas].map(l => linhaHierarquica(l, rec, true)).join("")}</tfoot>
    </table></div>
    <h4 style="margin-top:16px">Quadro II — Despesas orçamentárias</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Especificação</th><th class="num">Dotação inicial</th><th class="num">Dotação atualizada</th>
        <th class="num">Empenhada</th><th class="num">Liquidada</th><th class="num">Paga</th><th class="num">Saldo da dotação</th></tr></thead>
      <tbody>${d.despesas.map(l => linhaHierarquica(l, desp)).join("")}</tbody>
      <tfoot>${[d.totalDespesas, d.superavit, d.totalGeralDespesas].map(l => linhaHierarquica(l, desp, true)).join("")}</tfoot>
    </table></div>
    <h4 style="margin-top:16px">Quadro III — Indicadores</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Indicador</th><th>Fórmula</th><th class="num">Valor</th></tr></thead>
      <tbody>
        <tr><td>Resultado orçamentário corrente</td><td>Receitas correntes − despesas correntes (realizadas)</td><td class="num">${formatMoney(ind.resultadoCorrente)}</td></tr>
        <tr><td>Resultado orçamentário do período</td><td>Receitas (I) − despesas (III) realizadas</td>
          <td class="num" style="color:${resultado < 0 ? "var(--danger-text)" : "inherit"}">${formatMoney(ind.resultadoPeriodo)}</td></tr>
        <tr><td>Índice de rigidez orçamentária</td><td>(Despesas fixas + parcelas) ÷ receita prevista (atualizadas)</td><td class="num">${percentual(ind.rigidez)}</td></tr>
        <tr><td>Execução da receita</td><td>Realizada ÷ previsão atualizada</td><td class="num">${percentual(ind.execucaoReceita)}</td></tr>
        <tr><td>Execução da despesa</td><td>Paga ÷ dotação atualizada</td><td class="num">${percentual(ind.execucaoDespesa)}</td></tr>
      </tbody>
    </table></div></div>`;
}

async function renderBf(saida) {
  const params = paramsPeriodicos();
  const d = await tentar(() => api("/relatorios/bf", { params }));
  if (!d) return;
  const cols = ["atual", "anterior"];
  const ind = d.indicadores;
  saida.innerHTML = `<div class="card">
    <div class="card-header"><h3 class="card-title">Balanço Financeiro — ${rotuloPeriodoDre(d)} — ${params.titularidade}</h3>
      ${selo(d.equilibrado, "EQUILIBRADO ✓", "DESEQUILIBRADO")}</div>
    <p class="page-subtitle" style="margin-bottom:12px">${formatDateBR(d.inicio)} a ${formatDateBR(d.fim)}
      (anterior: ${formatDateBR(d.inicioAnterior)} a ${formatDateBR(d.fimAnterior)}). Caixa = contas 1.1.1.x, sem o VA;
      cada movimento é classificado pela conta de contrapartida. Parcelas descontadas em folha não passam pelo caixa.</p>
    <h4>Quadro I — Ingressos</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Especificação</th><th class="num">Período atual</th><th class="num">Período anterior</th></tr></thead>
      <tbody>${d.ingressos.map(l => linhaHierarquica(l, cols)).join("")}</tbody>
      <tfoot>${linhaHierarquica(d.totalIngressos, cols, true)}</tfoot>
    </table></div>
    <h4 style="margin-top:16px">Quadro II — Dispêndios</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Especificação</th><th class="num">Período atual</th><th class="num">Período anterior</th></tr></thead>
      <tbody>${d.dispendios.map(l => linhaHierarquica(l, cols)).join("")}</tbody>
      <tfoot>${linhaHierarquica(d.totalDispendios, cols, true)}</tfoot>
    </table></div>
    <h4 style="margin-top:16px">Quadro III — Indicadores do período</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Indicador</th><th>Fórmula</th><th class="num">Valor</th></tr></thead>
      <tbody>
        <tr><td>Variação líquida de caixa</td><td>Saldo para o período seguinte (VIII) − saldo anterior (IV)</td><td class="num">${formatMoney(ind.variacaoCaixa)}</td></tr>
        <tr><td>Comprometimento da renda com dívidas e pensões</td><td>(Parcelas contratuais + pensões) ÷ receitas orçamentárias (I)</td><td class="num">${percentual(ind.comprometimentoRenda)}</td></tr>
        <tr><td>Autonomia financeira</td><td>Saldo final (VIII) ÷ despesas orçamentárias (V)</td><td class="num">${percentual(ind.autonomia)}</td></tr>
      </tbody>
    </table></div></div>`;
}
