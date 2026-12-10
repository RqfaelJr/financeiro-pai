package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;

public record ContratoResponse(
        Long id,
        String credor,
        String numeroContrato,
        Long contaId,
        String codigoConta,
        Titularidade titularidade,
        BigDecimal valorOriginal,
        BigDecimal saldoDevedorInicial,
        BigDecimal saldoAtual,
        BigDecimal valorParcela,
        Integer parcelasAVencer,
        BigDecimal taxaMensal,
        LocalDate inicioCarencia,
        StatusContrato status,
        LocalDate dataContratacao,
        String justificativaNorma1,
        boolean descontoEmFolha
) {

    public static ContratoResponse of(ContratoPassivo c, BigDecimal saldoAtual) {
        return new ContratoResponse(c.getId(), c.getCredor(), c.getNumeroContrato(), c.getConta().getId(),
                c.getConta().getCodigo(), c.getTitularidade(), c.getValorOriginal(), c.getSaldoDevedorInicial(),
                saldoAtual, c.getValorParcela(), c.getParcelasAVencer(), c.getTaxaMensal(), c.getInicioCarencia(),
                c.getStatus(), c.getDataContratacao(), c.getJustificativaNorma1(), c.isDescontoEmFolha());
    }
}
