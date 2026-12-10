package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.time.LocalDate;

/**
 * Filtros da lista de lançamentos (Manual 5.4, item 3); campo vazio não filtra. contaId pode ser sintética
 * (inclui as filhas); lado restringe a conta ao débito ou ao crédito. texto: todas as palavras no histórico
 * ou na categoria, sem diferença de maiúsculas e acentos.
 */
public record FiltroLancamentos(
        LocalDate inicio,
        LocalDate fim,
        Titularidade titularidade,
        Long contaId,
        Natureza lado,
        String texto
) {
}
