package junior.rafael.financeiro.request;

/**
 * Conciliação declarada no Modal de Fechamento (etapa 2): saldo da 1.1.1.01 conferido com o extrato do BB e parcelas e
 * faturas do mês conferidas. As duas são obrigatórias para fechar.
 */
public record FechamentoRequest(boolean saldoBancoConferido, boolean parcelasConferidas) {
}
