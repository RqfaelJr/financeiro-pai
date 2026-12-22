package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.NaturezaConta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.conta.StatusConta;
import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

/** movimentada: a conta tem lançamentos, então sai do plano por inativação, nunca por exclusão. */
public record ContaResponse(
        Long id,
        String codigo,
        String titulo,
        String codigoPai,
        NaturezaConta natureza,
        TipoConta tipo,
        ClassificacaoDfc classificacaoDfc,
        Regime regime,
        Titularidade titularidadeSugerida,
        StatusConta status,
        boolean gastoVariavel,
        boolean movimentada
) {

    public static ContaResponse fromEntity(Conta c, boolean movimentada) {
        return new ContaResponse(c.getId(), c.getCodigo(), c.getTitulo(),
                c.getPai() == null ? null : c.getPai().getCodigo(),
                c.getNatureza(), c.getTipo(), c.getClassificacaoDfc(), c.getRegime(),
                c.getTitularidadeSugerida(), c.getStatus(), c.isGastoVariavel(), movimentada);
    }
}
