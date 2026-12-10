package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;

/** saldoDevedorInicial só é lido na criação; na edição é ignorado. */
public record ContratoRequest(
        String credor,
        String numeroContrato,
        Long contaId,
        Titularidade titularidade,
        BigDecimal valorOriginal,
        BigDecimal saldoDevedorInicial,
        BigDecimal valorParcela,
        Integer parcelasAVencer,
        BigDecimal taxaMensal,
        LocalDate inicioCarencia,
        StatusContrato status,
        LocalDate dataContratacao,
        String justificativaNorma1,
        // Só para contrato posterior à carga: conta que recebe o valor contratado (ex.: 1.1.1.01)
        Long contaContrapartidaId,
        // Parcela descontada no contracheque: o pagamento credita 1.1.3.01 em vez do banco
        boolean descontoEmFolha
) {
}
