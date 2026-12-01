const API_BASE_URL = "http://localhost:8080/api/v1";

/**
 * Chama a API. Erros de regra (422) e de recurso (404) chegam como {codigo, mensagem}
 * e viram um Error com a mensagem do backend.
 */
async function api(path, { method = "GET", body, params } = {}) {
  const url = new URL(API_BASE_URL + path);
  Object.entries(params || {}).forEach(([k, v]) => {
    if (v !== undefined && v !== null && v !== "") url.searchParams.set(k, v);
  });
  const resp = await fetch(url, {
    method,
    headers: body !== undefined ? { "Content-Type": "application/json" } : {},
    body: body !== undefined ? JSON.stringify(body) : undefined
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
