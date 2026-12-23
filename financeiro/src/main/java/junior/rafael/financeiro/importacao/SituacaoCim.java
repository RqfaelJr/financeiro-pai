package junior.rafael.financeiro.importacao;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Meses do CIM no exercício (versão vigente, PIX × banco ao vivo) e o log de conciliação, do mais recente. */
public record SituacaoCim(List<Mes> meses, List<Log> log) {

    public record Mes(String mes, int versao, String statusMes, BigDecimal repassePrevisto,
                      BigDecimal pixEfetivamenteTransferido, BigDecimal pixNoBanco, BigDecimal saldoInicial,
                      BigDecimal saldoFinal, ImportacaoCimResultado.Conferencia pixXBanco, LocalDateTime importadoEm) {
    }

    public record Log(String mes, String codigo, boolean ok, String mensagem, LocalDateTime registradoEm) {
    }
}
