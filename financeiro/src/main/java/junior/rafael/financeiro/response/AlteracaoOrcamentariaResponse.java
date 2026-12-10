package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.orcamento.AlteracaoOrcamentaria;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

public record AlteracaoOrcamentariaResponse(
        Long id,
        Long itemId,
        String codigoConta,
        String rubrica,
        BigDecimal valorAnterior,
        BigDecimal valorNovo,
        LocalDate dataVigencia,
        String motivo,
        LocalDateTime registradoEm
) {

    public static AlteracaoOrcamentariaResponse of(AlteracaoOrcamentaria a) {
        return new AlteracaoOrcamentariaResponse(a.getId(), a.getItem().getId(), a.getItem().getConta().getCodigo(),
                a.getItem().getRubrica(), a.getValorAnterior(), a.getValorNovo(), a.getDataVigencia(), a.getMotivo(),
                a.getRegistradoEm());
    }
}
