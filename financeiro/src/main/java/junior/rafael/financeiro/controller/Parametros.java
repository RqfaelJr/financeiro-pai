package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;

import java.util.Locale;

/** Leitura dos parâmetros comuns da API: inválido vira 422 com mensagem, nunca 500. */
final class Parametros {

    private Parametros() {
    }

    /** Vazio ou CONSOLIDADO (sem diferença de maiúsculas) = todos os titulares (nulo). */
    static Titularidade titularidade(String valor) {
        if (valor == null || valor.isBlank() || valor.trim().equalsIgnoreCase("CONSOLIDADO")) {
            return null;
        }
        try {
            return Titularidade.valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new RegraContabilException("TITULARIDADE_INVALIDA", "Titularidade desconhecida: " + valor);
        }
    }

    static int exercicio(int exercicio) {
        if (exercicio < 2000 || exercicio > 2100) {
            throw new RegraContabilException("EXERCICIO_INVALIDO", "Exercício fora da faixa 2000–2100: " + exercicio);
        }
        return exercicio;
    }
}
