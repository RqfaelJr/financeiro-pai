package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Partida;

import java.math.BigDecimal;

public record PartidaResponse(Long contaId, String codigoConta, String tituloConta, Natureza natureza, BigDecimal valor) {

    public static PartidaResponse fromEntity(Partida p) {
        return new PartidaResponse(p.getConta().getId(), p.getConta().getCodigo(), p.getConta().getTitulo(),
                p.getNatureza(), p.getValor());
    }
}
