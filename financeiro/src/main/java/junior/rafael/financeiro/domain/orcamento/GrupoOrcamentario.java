package junior.rafael.financeiro.domain.orcamento;

/** Grupos da grade orçamentária (Manual 5.4, item 6.a.ii), na ordem em que aparecem na planilha. */
public enum GrupoOrcamentario {
    RECEITA_ORDINARIA,
    RENDA_EXTRA,
    RECEITA_FINANCEIRA,
    DESPESA_FIXA_SAUDE,
    APORTE_PREVIDENCIA,
    /** Derivado dos contratos ATIVO e CARENCIA_FUTURA; nunca gravado como item. */
    PARCELA_DIVIDA,
    /** Teto de gastos variáveis da Norma 3. */
    GASTO_VARIAVEL;

    public boolean receita() {
        return this == RECEITA_ORDINARIA || this == RENDA_EXTRA || this == RECEITA_FINANCEIRA;
    }
}
