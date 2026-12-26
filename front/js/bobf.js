/* BO, BF e DFC (abas de Relatórios), no layout MCASP das abas BO_Balanco_Orcamentario, BF_Balanco_Financeiro e DFC_Fluxos_Caixa da planilha. */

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

/** Chaves internas da DFC (outros fluxos e conciliação) que não são referência de leitura: Ref. fica em branco. */
const REFS_INTERNAS = new Set(["O", "VAR", "SI", "SF", "SFBF", "DIF"]);

/** Linha no padrão da DRE: Ref. (ordem), descrição e Conta (grupo PCASP; vazia em títulos e totais). */
function linhaHierarquica(l, colunas, destaque) {
  const forte = l.nivel === 1 || destaque;
  return `<tr class="${forte ? "row-total" : ""}">
    <td class="nivel-${l.nivel}">${REFS_INTERNAS.has(l.referencia) ? "" : escapeHtml(l.referencia)}</td>
    <td class="nivel-${l.nivel}">${forte ? `<strong>${escapeHtml(l.titulo)}</strong>` : escapeHtml(l.titulo)}</td>
    <td><small>${escapeHtml(l.codigoConta)}</small></td>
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
      <thead><tr><th>Ref.</th><th>Especificação</th><th>Conta</th><th class="num">Previsão inicial</th><th class="num">Previsão atualizada</th>
        <th class="num">Realizada</th><th class="num">Saldo a realizar ${ajuda("Previsão atualizada − realizada. Negativo (−) = arrecadou mais que o previsto (excesso de arrecadação).")}</th></tr></thead>
      <tbody>${d.receitas.map(l => linhaHierarquica(l, rec)).join("")}</tbody>
      <tfoot>${[d.totalReceitas, d.deficit, d.totalGeralReceitas].map(l => linhaHierarquica(l, rec, true)).join("")}</tfoot>
    </table></div>
    <h4 style="margin-top:16px">Quadro II — Despesas orçamentárias</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Ref.</th><th>Especificação</th><th>Conta</th><th class="num">Dotação inicial</th><th class="num">Dotação atualizada</th>
        <th class="num">Empenhada</th><th class="num">Liquidada</th><th class="num">Paga</th><th class="num">Saldo da dotação ${ajuda("Dotação atualizada − paga. Positivo (+) = margem livre; negativo (−) = estouro do orçamento.")}</th></tr></thead>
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
      <thead><tr><th>Ref.</th><th>Especificação</th><th>Conta</th><th class="num">Período atual</th><th class="num">Período anterior</th></tr></thead>
      <tbody>${d.ingressos.map(l => linhaHierarquica(l, cols)).join("")}</tbody>
      <tfoot>${linhaHierarquica(d.totalIngressos, cols, true)}</tfoot>
    </table></div>
    <h4 style="margin-top:16px">Quadro II — Dispêndios</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Ref.</th><th>Especificação</th><th>Conta</th><th class="num">Período atual</th><th class="num">Período anterior</th></tr></thead>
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

function quadroDfc(titulo, linhas, cols) {
  return `<h4 style="margin-top:16px">${titulo}</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Ref.</th><th>Especificação</th><th>Conta</th><th class="num">Período atual</th><th class="num">Período anterior</th></tr></thead>
      <tbody>${linhas.map(l => linhaHierarquica(l, cols)).join("")}</tbody>
    </table></div>`;
}

async function renderDfc(saida) {
  const params = paramsPeriodicos();
  const d = await tentar(() => api("/relatorios/dfc", { params }));
  if (!d) return;
  const cols = ["atual", "anterior"];
  const ind = d.indicadores;
  const cobertura = ind.coberturaDivida === null ? "—" : Number(ind.coberturaDivida).toFixed(2).replace(".", ",");
  saida.innerHTML = `<div class="card">
    <div class="card-header"><h3 class="card-title">Demonstração dos Fluxos de Caixa — ${rotuloPeriodoDre(d)} — ${params.titularidade} ${ajuda(
      "Operacional: salários, despesas do dia a dia, pensões, utilidades e juros das dívidas. Investimento: aplicações, "
      + "previdência e compra/venda de bens. Financiamento: empréstimos recebidos e amortização das dívidas (parcelas e Avalanche).")}</h3>
      ${selo(d.conciliado, "CONCILIADO ✓", "DIVERGÊNCIA CONTÁBIL ✗")}</div>
    <p class="page-subtitle" style="margin-bottom:12px">${formatDateBR(d.inicio)} a ${formatDateBR(d.fim)}
      (anterior: ${formatDateBR(d.inicioAnterior)} a ${formatDateBR(d.fimAnterior)}). Caixa = contas 1.1.1.x, sem o VA;
      cada movimento é classificado pela Classificação DFC da conta de contrapartida.</p>
    ${quadroDfc("Quadro I — Atividades operacionais", d.operacionais, cols)}
    ${quadroDfc("Quadro II — Atividades de investimento", d.investimento, cols)}
    ${quadroDfc("Quadro III — Atividades de financiamento", d.financiamento, cols)}
    ${quadroDfc("Outros fluxos (contrapartida “Não se aplica”)", d.outros, cols)}
    ${quadroDfc("Quadro IV — Variação das disponibilidades e conciliação com o BF", d.conciliacao, cols)}
    <h4 style="margin-top:16px">Quadro V — Indicadores de fluxo de caixa</h4>
    <div class="table-wrap"><table>
      <thead><tr><th>Indicador</th><th>Fórmula</th><th class="num">Valor</th></tr></thead>
      <tbody>
        <tr><td>Geração operacional de caixa (FCO)</td><td>Fluxo líquido das atividades operacionais (A)</td><td class="num">${formatMoney(ind.geracaoOperacional)}</td></tr>
        <tr><td>Margem de caixa operacional</td><td>A ÷ ingressos operacionais (1)</td><td class="num">${percentual(ind.margemOperacional)}</td></tr>
        <tr><td>Cobertura do serviço da dívida</td><td>A ÷ desembolsos de financiamento (6)</td><td class="num">${cobertura}</td></tr>
        <tr><td>Consumo de caixa pelo financiamento</td><td>Desembolsos de financiamento (6) ÷ ingressos operacionais (1)</td><td class="num">${percentual(ind.consumoFinanciamento)}</td></tr>
      </tbody>
    </table></div>
    <p class="page-subtitle" style="margin-top:12px">Nota: Juros (Operacional 2.3) e amortização (Financiamento 6.1) aparecem separado na DFC; somados, correspondem a parcela cheia do BO/BF.</p></div>`;
}
