const API_BASE_URL = "http://localhost:8080/api/v1";

/**
 * Chama a API. Erros de regra (422) e de recurso (404) chegam como {codigo, mensagem}
 * e viram um Error com a mensagem do backend.
 */
// csv: texto enviado cru como text/csv (importação de CSV), no lugar de body.
// arquivo: File enviado em binário (importação do .xlsx), no lugar de body.
async function api(path, { method = "GET", body, params, csv, arquivo } = {}) {
  const url = new URL(API_BASE_URL + path);
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== "") url.searchParams.set(k, v);
  });
  const resp = await fetch(url, {
    method,
    headers: arquivo !== undefined ? { "Content-Type": "application/octet-stream" }
      : csv !== undefined ? { "Content-Type": "text/csv; charset=UTF-8" }
      : body !== undefined ? { "Content-Type": "application/json" } : {},
    body: arquivo !== undefined ? arquivo : csv !== undefined ? csv : body !== undefined ? JSON.stringify(body) : undefined
  });
  if (resp.status === 204) return null;
  const texto = await resp.text();
  const dados = texto ? JSON.parse(texto) : null;
  if (!resp.ok) {
    const erro = new Error((dados && dados.mensagem) || `Erro ${resp.status} ao chamar ${path}`);
    erro.codigo = dados && dados.codigo;
    throw erro;
  }
  return dados;
}
