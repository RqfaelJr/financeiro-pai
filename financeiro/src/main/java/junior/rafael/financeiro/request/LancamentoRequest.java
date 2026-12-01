package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.time.LocalDate;
import java.util.List;

public record LancamentoRequest(
        LocalDate data,
        String historico,
        Titularidade titularidade,
        String categoria,
        String idExterno,
        List<PartidaRequest> partidas
) {
}
