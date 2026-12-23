package junior.rafael.financeiro.domain.cim;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Uma linha do CIM já lida e validada (16 colunas, na ordem do cabeçalho oficial). */
public record LinhaCim(int numero, LocalDate mesReferencia, String modoCalculo, BigDecimal saldoInicial,
                       BigDecimal receitaSalarioLiquido, BigDecimal receitaExtras, BigDecimal resgateReserva,
                       BigDecimal totalReceitas, BigDecimal totalDespesasPessoais, BigDecimal cotaMensal,
                       BigDecimal repassePrevisto, BigDecimal pixEfetivamenteTransferido, BigDecimal ajusteConciliacao,
                       BigDecimal saldoFinal, String statusMes, LocalDate dataFechamento, String justificativaReabertura,
                       String linhaOriginal) {
}
