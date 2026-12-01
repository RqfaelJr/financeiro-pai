package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.lancamento.Natureza;

import java.math.BigDecimal;

/** contratoId é opcional: vincula a partida a um contrato de passivo para compor o saldo devedor dele. */
public record PartidaRequest(Long contaId, Natureza natureza, BigDecimal valor, Long contratoId) {

    public PartidaRequest(Long contaId, Natureza natureza, BigDecimal valor) {
        this(contaId, natureza, valor, null);
    }
}
