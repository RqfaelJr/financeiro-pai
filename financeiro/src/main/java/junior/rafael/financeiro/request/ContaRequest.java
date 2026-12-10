package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

public record ContaRequest(
        String codigo,
        String titulo,
        ClassificacaoDfc classificacaoDfc,
        Regime regime,
        Titularidade titularidadeSugerida
) {
}
