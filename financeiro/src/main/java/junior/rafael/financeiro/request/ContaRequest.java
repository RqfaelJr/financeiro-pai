package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

/** gastoVariavel: despesa que consome o teto da Norma 3 (só classe 3); vazio = não, ou mantém na edição. */
public record ContaRequest(
        String codigo,
        String titulo,
        ClassificacaoDfc classificacaoDfc,
        Regime regime,
        Titularidade titularidadeSugerida,
        Boolean gastoVariavel
) {

    public ContaRequest(String codigo, String titulo, ClassificacaoDfc classificacaoDfc, Regime regime,
                        Titularidade titularidadeSugerida) {
        this(codigo, titulo, classificacaoDfc, regime, titularidadeSugerida, null);
    }
}
