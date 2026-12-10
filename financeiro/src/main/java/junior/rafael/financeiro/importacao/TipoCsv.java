package junior.rafael.financeiro.importacao;

/** Os arquivos CSV individuais do contrato planilha → sistema (Manual, Seção 5.4, item 6). */
public enum TipoCsv {
    PLANO_CONTAS,
    INVENTARIO_PASSIVOS,
    LANCAMENTOS,
    /** Layout de 10 colunas da aba Realizado: a conta sai do de-para de Categoria + Tipo. */
    REALIZADO
}
