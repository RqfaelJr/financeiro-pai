package junior.rafael.financeiro.domain.contrato;

public enum TipoAjuste {
    /** Juros ou encargos acumulados incorporados ao saldo: D 3.5.1.01 / C passivo. */
    JUROS_INCORPORADOS,
    /** Desconto obtido em acordo: D passivo / C 4.3.2.01. */
    DESAGIO,
    /** Troca da conta contábil do contrato: D conta antiga / C conta nova, pelo saldo atual. */
    RECLASSIFICACAO
}
