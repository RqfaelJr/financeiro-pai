package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.util.List;

public record ImportacaoResultado(
        boolean simulacao,
        int contasCriadas,
        int contratosCriados,
        int lancamentosCriados,
        int lancamentosIgnorados,
        List<AberturaResumo> aberturas,
        List<ContratoPrevia> contratos
) {

    public record AberturaResumo(Titularidade titularidade, BigDecimal patrimonioLiquido) {
    }

    public record ContratoPrevia(
            String credor,
            String numeroContrato,
            Titularidade titularidade,
            BigDecimal saldoDevedor,
            String codigoConta,
            boolean jaExistia
    ) {
    }
}
