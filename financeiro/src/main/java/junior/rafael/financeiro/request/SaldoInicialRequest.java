package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;

public record SaldoInicialRequest(Titularidade titularidade, BigDecimal valor) {
}
