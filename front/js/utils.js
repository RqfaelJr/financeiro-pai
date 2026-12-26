/* Layout comum (topbar + menu lateral), modal, toast e formatadores. */

const ROTAS = [
  { id: "painel", titulo: "🏠 Painel Principal", href: "index.html" },
  { id: "cadastros", titulo: "📝 Cadastros", href: "pages/cadastros.html" },
  { id: "lancamentos", titulo: "💳 Lançamentos", href: "pages/lancamentos.html" },
  { id: "orcamento", titulo: "📊 Orçamento", href: "pages/orcamento.html" },
  { id: "dco", titulo: "📉 DCO (Orçamento)", href: "pages/dco.html" },
  { id: "projecao", titulo: "🧭 Projeção AFO", href: "pages/projecao.html" },
  { id: "relatorios", titulo: "📈 Relatórios", href: "pages/relatorios.html" },
  { id: "importacao", titulo: "🔄 Importação / Exportação", href: "pages/importacao.html" }
];

const TITULARES = ["RAFAEL", "MARISA", "COMUM"];

function raizDoSite() {
  return window.location.pathname.includes("/pages/") ? "../" : "";
}

function montarLayout(rotaAtiva, contexto) {
  const raiz = raizDoSite();
  document.body.insertAdjacentHTML("afterbegin", `
    <header class="topbar">
      <div class="topbar-left">
        <button type="button" class="menu-toggle" id="btnMenuToggle" aria-label="Alternar menu">☰</button>
        <a class="brand-logo" href="${raiz}index.html" style="text-decoration:none">
          <span class="brand-badge">SCF</span><span>Sistema de Controle Familiar</span>
        </a>
        <span class="topbar-divider">|</span>
        <span class="topbar-context">${escapeHtml(contexto)}</span>
      </div>
      <div class="topbar-right no-print" id="topbarRight"></div>
    </header>
    <div class="app-shell">
      <aside class="sidebar" id="sidebar">
        <div class="sidebar-group-title">Navegação</div>
        ${ROTAS.map(r => `<a class="nav-item ${r.id === rotaAtiva ? "active" : ""}" style="text-decoration:none;display:block"
            href="${raiz}${r.href}">${r.titulo}</a>`).join("")}
        <div class="sidebar-footer">
          <strong>Exercício Base: 2027</strong><br />
          Titulares: <em>RAFAEL</em>, <em>MARISA</em>, <em>COMUM</em><br />
          <span id="versoesRodape" class="versoes-rodape"></span>
          <a class="sobre-link no-print" id="btnSobre">ℹ️ Sobre o Sistema</a>
        </div>
      </aside>
      <main class="main-content" id="mainContent"></main>
    </div>
    <div class="modal-backdrop" id="modalBackdrop" role="dialog" aria-modal="true">
      <div class="modal-card">
        <div class="modal-header">
          <h3 class="modal-title" id="modalTitle"></h3>
          <button type="button" class="modal-close" id="modalClose" aria-label="Fechar">✕</button>
        </div>
        <div class="modal-body" id="modalBody"></div>
        <div class="modal-footer" id="modalFooter"></div>
      </div>
    </div>
    <div class="toast-container" id="toastContainer"></div>`);
  document.getElementById("btnMenuToggle").addEventListener("click", () =>
    document.getElementById("sidebar").classList.toggle("open"));
  document.getElementById("btnSobre").addEventListener("click", abrirSobre);
  carregarRodape();
  document.getElementById("modalClose").addEventListener("click", fecharModal);
  document.addEventListener("keydown", e => { if (e.key === "Escape") { fecharModal(); fecharAjudas(); } });
  // Ajuda "?": abre no clique/toque (celular) e fecha ao clicar fora; no computador também abre ao passar o mouse
  document.addEventListener("click", e => {
    const botao = e.target.closest(".ajuda");
    const aberta = botao && botao.classList.contains("aberta");
    fecharAjudas();
    if (botao && !aberta) botao.classList.add("aberta");
  });
  document.getElementById("modalBackdrop").addEventListener("click", e => {
    if (e.target.id === "modalBackdrop") fecharModal();
  });
  return document.getElementById("mainContent");
}

function abrirModal({ titulo, corpo, rodape }) {
  document.getElementById("modalTitle").textContent = titulo;
  document.getElementById("modalBody").innerHTML = corpo;
  document.getElementById("modalFooter").innerHTML = rodape ||
    `<button type="button" class="btn" onclick="fecharModal()">Fechar</button>`;
  document.getElementById("modalBackdrop").classList.add("open");
}

let sobreCache = null;

async function obterSobre() {
  if (!sobreCache) sobreCache = await api("/sistema/sobre");
  return sobreCache;
}

/** Rodapé do menu com as versões vigentes e o aviso de modo ensaio na barra do topo. */
async function carregarRodape() {
  let s;
  try { s = await obterSobre(); } catch (e) { return; }
  const c = s.compatibilidade;
  document.getElementById("versoesRodape").textContent =
    `Sistema de Controle Familiar v${s.versao} • Manuais ${c.manualRegras} / Orçamento ${c.orcamento}`;
  if (s.modoEnsaio) {
    document.getElementById("topbarRight").insertAdjacentHTML("afterbegin",
      `<span class="badge badge-danger" title="Trava de data do fechamento desligada (SCF_ENSAIO)">MODO ENSAIO</span>`);
  }
}

/** "Sobre o Sistema" (MGS v1.9, 4.3.1): identificação, compatibilidade, créditos, status e changelog (GET /sistema/sobre). */
async function abrirSobre() {
  const s = await tentar(obterSobre);
  if (!s) return;
  const linha = (rotulo, valor) => `<tr><td>${rotulo}</td><td>${valor}</td></tr>`;
  const c = s.compatibilidade;
  const build = s.dataBuild ? new Date(s.dataBuild).toLocaleString("pt-BR") : "—";
  abrirModal({
    titulo: "Sobre o Sistema",
    corpo: `<h4>Identificação &amp; versão</h4>
      <div class="table-wrap"><table class="sobre-versoes"><tbody>
        ${linha("Sistema", escapeHtml(s.nome))}
        ${linha("Versão", escapeHtml(s.versao))}
        ${linha("Build", escapeHtml(build))}
        ${linha("Compatibilidade", `manualRegras: ${escapeHtml(c.manualRegras)} · pcasp: ${escapeHtml(c.pcasp)}
          · orcamento: ${escapeHtml(c.orcamento)} · planilha: ${escapeHtml(c.planilha)}`)}
      </tbody></table></div>
      <h4 style="margin-top:14px">Créditos da equipe</h4>
      <ul class="lista-creditos">${s.creditos.map(k => `<li><strong>${escapeHtml(k.nome)}</strong><br /><small>${escapeHtml(k.papel)}</small></li>`).join("")}</ul>
      <h4 style="margin-top:14px">Últimas melhorias</h4>
      <div class="changelog">${s.changelog.slice(0, 5).map(e => `<div class="changelog-item">
        <strong>v${escapeHtml(e.versao)} · ${formatDateBR(e.data)} — ${escapeHtml(e.titulo)}</strong>
        <ul>${e.itens.map(i => `<li>${escapeHtml(i)}</li>`).join("")}</ul></div>`).join("")}</div>
      <h4 style="margin-top:14px">Status técnico</h4>
      <p>Ambiente: ${escapeHtml(s.ambiente)} · Exercício ativo: ${s.exercicio}
        ${s.modoEnsaio ? ` · <span class="badge badge-danger">MODO ENSAIO</span> trava de data do fechamento desligada` : ""}</p>`
  });
}

let acaoConfirmada = null;

/**
 * Confirmação antes de excluir, inativar ou reativar: nunca em 1 clique. resumo: pares [rótulo, valor em HTML];
 * perigo deixa o botão vermelho. A ação roda só no clique de confirmar.
 */
function confirmarAcao({ titulo, resumo, aviso, rotulo, perigo, acao }) {
  acaoConfirmada = acao;
  abrirModal({
    titulo,
    corpo: `<div class="table-wrap"><table class="resumo-confirmacao"><tbody>
        ${resumo.map(([r, v]) => `<tr><th>${r}</th><td>${v}</td></tr>`).join("")}
      </tbody></table></div>
      ${aviso ? `<p class="page-subtitle" style="margin-top:12px">${aviso}</p>` : ""}`,
    rodape: `<button type="button" class="btn" onclick="fecharModal()">Cancelar</button>
      <button type="button" class="btn ${perigo ? "btn-danger" : "btn-primary"}" id="btnConfirmarAcao" onclick="executarAcaoConfirmada()">${rotulo}</button>`
  });
}

async function executarAcaoConfirmada() {
  const botao = document.getElementById("btnConfirmarAcao");
  botao.disabled = true;
  const ok = await tentar(async () => { await acaoConfirmada(); return true; });
  if (ok) fecharModal(); else botao.disabled = false;
}

/** Ícone "?" discreto com balão de ajuda curta (hover no computador, toque no celular). */
function ajuda(texto) {
  return `<button type="button" class="ajuda no-print" aria-label="Ajuda: ${escapeHtml(texto)}" data-ajuda="${escapeHtml(texto)}">?</button>`;
}

function fecharAjudas() {
  document.querySelectorAll(".ajuda.aberta").forEach(a => a.classList.remove("aberta"));
}

function fecharModal() {
  document.getElementById("modalBackdrop").classList.remove("open");
}

function toast(mensagem, tipo = "info") {
  const el = document.createElement("div");
  el.className = "toast";
  if (tipo === "erro") el.style.borderLeft = "4px solid var(--danger-text)";
  el.textContent = mensagem;
  document.getElementById("toastContainer").appendChild(el);
  setTimeout(() => el.remove(), tipo === "erro" ? 7000 : 3500);
}

/** Executa uma ação assíncrona mostrando o erro do backend num toast. */
async function tentar(acao) {
  try {
    return await acao();
  } catch (e) {
    toast(e.message, "erro");
    return undefined;
  }
}

function formatMoney(value) {
  const num = typeof value === "string" ? parseFloat(value) : value;
  return new Intl.NumberFormat("pt-BR", { style: "currency", currency: "BRL" }).format(num || 0);
}

function formatDateBR(dataString) {
  if (!dataString) return "";
  const [a, m, d] = dataString.split("T")[0].split("-");
  return `${d}/${m}/${a}`;
}

function hojeISO() {
  const d = new Date();
  return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
}

function primeiroDiaDoMes(iso) {
  return iso.slice(0, 8) + "01";
}

function ultimoDiaDoMes(iso) {
  const [a, m] = iso.split("-").map(Number);
  return new Date(Date.UTC(a, m, 0)).toISOString().slice(0, 10);
}

/** Aceita "1.234,56", "1234,56" e "1234.56". */
function parseNumber(value) {
  if (value === null || value === undefined || value === "") return 0;
  if (typeof value === "number") return value;
  let s = String(value).trim();
  if (s.includes(",")) s = s.replace(/\./g, "").replace(",", ".");
  const n = parseFloat(s);
  return isNaN(n) ? 0 : n;
}

function escapeHtml(str) {
  if (str === null || str === undefined) return "";
  return String(str).replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;").replace(/'/g, "&#39;");
}

function badgeTitular(t) {
  if (!t) return "";
  return `<span class="badge badge-${t.toLowerCase()}">${t}</span>`;
}

function opcoesTitular(selecionado, incluirConsolidado = false) {
  const lista = incluirConsolidado ? ["CONSOLIDADO", ...TITULARES] : TITULARES;
  return lista.map(t => `<option value="${t}" ${t === selecionado ? "selected" : ""}>${t}</option>`).join("");
}

function opcoesConta(contas, selecionadoId) {
  return contas.map(c => `<option value="${c.id}" ${c.id === selecionadoId ? "selected" : ""}>${escapeHtml(c.codigo)} — ${escapeHtml(c.titulo)}</option>`).join("");
}
