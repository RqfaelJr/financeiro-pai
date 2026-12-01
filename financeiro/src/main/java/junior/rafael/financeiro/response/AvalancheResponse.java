package junior.rafael.financeiro.response;

import java.util.List;

/** ativos: ordenados pela maior taxa mensal (Método Avalanche). */
public record AvalancheResponse(
        List<ContratoResponse> ativos,
        List<ContratoResponse> carenciaFutura,
        List<ContratoResponse> emAtraso
) {
}
