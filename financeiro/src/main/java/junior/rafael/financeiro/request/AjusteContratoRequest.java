package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.contrato.TipoAjuste;

import java.math.BigDecimal;
import java.time.LocalDate;

/** valor é usado em JUROS_INCORPORADOS e DESAGIO; contaDestinoId em RECLASSIFICACAO. */
public record AjusteContratoRequest(TipoAjuste tipo, LocalDate data, BigDecimal valor, Long contaDestinoId, String motivo) {
}
