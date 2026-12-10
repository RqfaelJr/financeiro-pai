/* Orçamento anual: grade de 12 meses por conta e titular, importação da planilha (.xlsx) e alterações. */

const main = montarLayout("orcamento", "Orçamento Anual");
const MESES = ["Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez"];
const SECOES = [
  { titulo: "1. Receitas", grupos: ["RECEITA_ORDINARIA", "RENDA_EXTRA", "RECEITA_FINANCEIRA"] },
  { titulo: "2. Despesas fixas e aporte de previdência", grupos: ["DESPESA_FIXA_SAUDE", "APORTE_PREVIDENCIA"] },
  { titulo: "3. Parcelas de dívidas (derivadas dos contratos)", grupos: ["PARCELA_DIVIDA"] },
  { titulo: "4. Gastos variáveis (teto da Norma 3)", grupos: ["GASTO_VARIAVEL"] }
];

let exercicio = 2027;
let titular = "CONSOLIDADO";
let grade = null;
let contas = [];
let arquivoXlsx = null;

main.innerHTML = `
  <div class="page-header">
    <div><h1 class="page-title">Orçamento Anual</h1>
      <p class="page-subtitle">Dotação mensal por conta e rubrica. Parcelas de dívida saem dos contratos ATIVO e em carência;
        toda mudança depois da dotação inicial fica no histórico de alterações.</p></div>
  </div>
  <div class="card">
    <div class="filters-row">
      <div class="form-group"><label>Exercício</label>
        <input type="number" class="form-control" id="fExercicio" value="${exercicio}" min="2027" max="2099" /></div>
      <div class="form-group"><label>Titular</label>
        <select class="form-control" id="fTitular">${opcoesTitular(titular, true)}</select></div>
      <div class="form-group"><label>&nbsp;</label>
        <button type="button" class="btn btn-primary" onclick="modalItem()">+ Nova rubrica</button></div>
    </div>
  </div>
  <div id="grade"></div>
  <div class="card">
    <div class="card-header"><h3 class="card-title">Importar da planilha</h3></div>
    <p class="page-subtitle" style="margin-bottom:12px">Na planilha: Arquivo → Fazer download → Microsoft Excel (.xlsx).
      O sistema lê a aba 6_Orcamento_Fluxo_Anual (seções 1, 2 e 4); as parcelas da seção 3 só são comparadas com os contratos.
      Rubricas já importadas que mudaram viram alterações orçamentárias.</p>
    <div class="filters-row">
      <div class="form-group"><label>Planilha (.xlsx)</label>
        <input type="file" accept=".xlsx" class="form-control" id="arquivoXlsx" /></div>
      <div class="form-group"><label>&nbsp;</label>
        <button type="button" class="btn btn-primary" id="btnPrevia">Gerar prévia</button></div>
    </div>
    <div id="previa"></div>
  </div>
  <div id="historico"></div>`;

document.getElementById("fExercicio").addEventListener("change", e => { exercicio = Number(e.target.value); carregar(); });
document.getElementById("fTitular").addEventListener("change", e => { titular = e.target.value; carregar(); });
document.getElementById("btnPrevia").addEventListener("click", previa);

async function carregar() {
  const [g, alteracoes, lista] = await Promise.all([
    api("/orcamento", { params: { exercicio, titularidade: titular } }),
    api("/orcamento/alteracoes", { params: { exercicio } }),
    api("/contas")
  ]);
  grade = g;
  contas = lista.filter(c => c.tipo === "ANALITICA" && c.status === "ATIVA" && /^(4\.|3\.|1\.2\.)/.test(c.codigo));
  renderGrade();
  renderHistorico(alteracoes);
}

/* ------------------------------ Grade ------------------------------ */

function renderGrade() {
  const cabecalho = `<tr><th>Conta</th><th>Rubrica</th><th>Titular</th>${MESES.map(m => `<th class="num">${m}</th>`).join("")}
    <th class="num">Total</th><th></th></tr>`;
  const corpo = SECOES.map(secao => {
    const itens = grade.itens.filter(i => secao.grupos.includes(i.grupo));
    const totais = somaMeses(secao.grupos.map(g => grade.totais[g]));
    return `<tr class="row-total"><td colspan="${MESES.length + 5}">${secao.titulo}</td></tr>
      ${itens.map(linhaItem).join("") || `<tr><td colspan="${MESES.length + 5}"><small>Nenhuma rubrica.</small></td></tr>`}
      ${linhaTotal("Total", totais)}`;
  }).join("");
  document.getElementById("grade").innerHTML = `
    <div class="card">
      <div class="card-header"><h3 class="card-title">Grade ${exercicio}${titular === "CONSOLIDADO" ? " — consolidado" : " — " + titular}</h3></div>
      <div class="table-wrap"><table>
        <thead>${cabecalho}</thead>
        <tbody>${corpo}${linhaTotal("Resultado (receitas − saídas)", grade.resultado, true)}</tbody>
      </table></div>
    </div>`;
}

function linhaItem(i) {
  const acao = i.id
    ? `<button type="button" class="btn btn-sm" onclick="modalItem(${i.id})">Editar</button>`
    : `<a class="btn btn-sm" href="cadastros.html" title="Parcela vem do contrato">Contrato</a>`;
  return `<tr>
    <td>${escapeHtml(i.codigoConta)}</td>
    <td style="min-width:220px" title="${escapeHtml(i.descricao || "")}">${escapeHtml(i.rubrica)}</td>
    <td>${badgeTitular(i.titularidade)}</td>
    ${i.valores.map(v => `<td class="num">${valorCurto(v)}</td>`).join("")}
    <td class="num"><strong>${valorCurto(i.total)}</strong></td>
    <td class="acoes">${acao}</td></tr>`;
}

function linhaTotal(rotulo, valores, sinal) {
  const total = valores.reduce((a, v) => a + Number(v), 0);
  const cor = v => sinal && Number(v) < 0 ? ` style="color:var(--danger-text)"` : "";
  return `<tr class="row-total"><td colspan="3">${rotulo}</td>
    ${valores.map(v => `<td class="num"${cor(v)}>${valorCurto(v)}</td>`).join("")}
    <td class="num"${cor(total)}>${valorCurto(total)}</td><td></td></tr>`;
}

function somaMeses(listas) {
  return MESES.map((_, m) => listas.reduce((a, l) => a + Number(l[m]), 0));
}

/** Sem "R$" para caber 12 meses na largura da tela. */
function valorCurto(v) {
  return new Intl.NumberFormat("pt-BR", { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(Number(v) || 0);
}

/* ------------------------------ Rubrica ------------------------------ */

function modalItem(id) {
  const i = id ? grade.itens.find(x => x.id === id) : null;
  const valores = i ? i.valores : MESES.map(() => 0);
  abrirModal({
    titulo: i ? `Editar rubrica — ${i.codigoConta}` : `Nova rubrica em ${exercicio}`,
    corpo: `
      <div class="grid-2">
        <div class="form-group"><label>Conta</label>
          <select class="form-control" id="mConta" ${i ? "disabled" : ""} onchange="ajustarGrupo()">
            ${opcoesConta(contas, i ? i.contaId : null)}</select></div>
        <div class="form-group"><label>Rubrica</label>
          <input class="form-control" id="mRubrica" value="${escapeHtml(i ? i.rubrica : "")}" /></div>
        <div class="form-group"><label>Titular</label>
          <select class="form-control" id="mTitular"><option value="">Sugerido pela conta</option>${opcoesTitular(i && i.titularidade)}</select></div>
        <div class="form-group" id="grupoDespesa"><label>Tipo de despesa</label>
          <select class="form-control" id="mGrupo">
            <option value="DESPESA_FIXA_SAUDE" ${i && i.grupo === "DESPESA_FIXA_SAUDE" ? "selected" : ""}>Despesa fixa</option>
            <option value="GASTO_VARIAVEL" ${i && i.grupo === "GASTO_VARIAVEL" ? "selected" : ""}>Gasto variável (teto Norma 3)</option>
          </select></div>
      </div>
      <div class="form-group"><label>Descrição / nota explicativa</label>
        <input class="form-control" id="mDescricao" value="${escapeHtml(i ? i.descricao || "" : "")}" /></div>
      <div style="display:grid;grid-template-columns:repeat(6,1fr);gap:8px;margin:12px 0">
        ${MESES.map((m, k) => `<div class="form-group"><label>${m}</label>
          <input class="form-control mes" data-mes="${k}" value="${valorCurto(valores[k])}" /></div>`).join("")}
      </div>
      <button type="button" class="btn btn-sm" onclick="replicarJaneiro()">Replicar janeiro para os 12 meses</button>
      <div class="form-group" style="margin-top:12px"><label>Motivo da alteração (obrigatório se mudar valores)</label>
        <input class="form-control" id="mMotivo" placeholder="Ex.: reajuste da conta de luz" /></div>`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
             <button type="button" class="btn btn-primary" onclick="salvarItem(${i ? i.id : "null"})">Salvar</button>`
  });
  ajustarGrupo();
}

/** Só despesas (classe 3) escolhem entre fixa e variável; os demais grupos saem da conta. */
function ajustarGrupo() {
  const conta = contas.find(c => c.id === Number(document.getElementById("mConta").value));
  document.getElementById("grupoDespesa").style.display = conta && conta.codigo.startsWith("3.") ? "" : "none";
}

function replicarJaneiro() {
  const campos = [...document.querySelectorAll("#modalBody .mes")];
  campos.forEach(c => { c.value = campos[0].value; });
}

async function salvarItem(id) {
  const contaId = Number(document.getElementById("mConta").value);
  const conta = contas.find(c => c.id === contaId);
  const body = {
    exercicio,
    contaId,
    rubrica: document.getElementById("mRubrica").value.trim(),
    descricao: document.getElementById("mDescricao").value.trim() || null,
    titularidade: document.getElementById("mTitular").value || null,
    grupo: conta && conta.codigo.startsWith("3.") ? document.getElementById("mGrupo").value : null,
    valores: [...document.querySelectorAll("#modalBody .mes")].map(c => parseNumber(c.value)),
    motivo: document.getElementById("mMotivo").value.trim() || null
  };
  const ok = await tentar(() => id
    ? api(`/orcamento/itens/${id}`, { method: "PUT", body })
    : api("/orcamento/itens", { method: "POST", body }));
  if (ok) { fecharModal(); toast("Rubrica salva."); carregar(); }
}

/* ------------------------------ Importação ------------------------------ */

async function previa() {
  arquivoXlsx = document.getElementById("arquivoXlsx").files[0];
  if (!arquivoXlsx) return toast("Escolha o arquivo .xlsx da planilha.", "erro");
  const r = await tentar(() => api("/importacao/orcamento", {
    method: "POST", arquivo: arquivoXlsx, params: { exercicio, simular: true }
  }));
  if (!r) return;
  document.getElementById("previa").innerHTML = `
    <div class="kpi-grid">
      <div class="kpi-card"><div class="kpi-label">Rubricas novas</div><div class="kpi-value">${r.itensCriados}</div></div>
      <div class="kpi-card"><div class="kpi-label">Rubricas alteradas</div><div class="kpi-value">${r.itensAlterados}</div>
        <div class="kpi-sub">viram alterações orçamentárias</div></div>
      <div class="kpi-card"><div class="kpi-label">Sem mudança</div><div class="kpi-value">${r.itensSemMudanca}</div></div>
    </div>
    ${r.avisos.length ? `<div class="alert-box alert-warning"><strong>Parcelas da planilha × contratos</strong>
      <ul style="margin:6px 0 0 18px">${r.avisos.map(a => `<li>${escapeHtml(a)}</li>`).join("")}</ul></div>` : ""}
    <div style="text-align:right">
      <button type="button" class="btn btn-success" onclick="confirmarImportacao()">Confirmar importação em ${exercicio}</button>
    </div>`;
}

async function confirmarImportacao() {
  const r = await tentar(() => api("/importacao/orcamento", {
    method: "POST", arquivo: arquivoXlsx, params: { exercicio }
  }));
  if (!r) return;
  document.getElementById("previa").innerHTML = `<div class="alert-box alert-success">Orçamento importado:
    ${r.itensCriados} rubricas novas, ${r.itensAlterados} alteradas, ${r.itensSemMudanca} sem mudança.</div>`;
  toast("Orçamento importado.");
  carregar();
}

/* ------------------------------ Histórico ------------------------------ */

function renderHistorico(alteracoes) {
  document.getElementById("historico").innerHTML = `
    <div class="card">
      <div class="card-header"><h3 class="card-title">Alterações orçamentárias ${exercicio} (${alteracoes.length})</h3></div>
      <div class="table-wrap"><table>
        <thead><tr><th>Registrada em</th><th>Vigência</th><th>Conta</th><th>Rubrica</th>
          <th class="num">Anterior</th><th class="num">Novo</th><th>Motivo</th></tr></thead>
        <tbody>${alteracoes.map(a => `<tr>
          <td>${formatDateBR(a.registradoEm)}</td><td>${MESES[Number(a.dataVigencia.slice(5, 7)) - 1]}/${a.dataVigencia.slice(0, 4)}</td>
          <td>${escapeHtml(a.codigoConta)}</td><td>${escapeHtml(a.rubrica)}</td>
          <td class="num">${formatMoney(a.valorAnterior)}</td><td class="num">${formatMoney(a.valorNovo)}</td>
          <td>${escapeHtml(a.motivo)}</td></tr>`).join("")
          || `<tr><td colspan="7"><small>Nenhuma alteração: o orçamento está na dotação inicial.</small></td></tr>`}</tbody>
      </table></div>
    </div>`;
}

tentar(carregar);
