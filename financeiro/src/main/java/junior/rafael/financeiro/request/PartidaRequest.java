package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.lancamento.Natureza;

import java.math.BigDecimal;

public record PartidaRequest(Long contaId, Natureza natureza, BigDecimal valor) {
}
