package junior.rafael.financeiro.importacao;

import java.text.Normalizer;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Regra de Mapeamento Legado da aba Realizado (Manual, Seção 5.4, item 6.a.iv): Categoria + Tipo → débito e crédito.
 * Contrapartida padrão 1.1.1.01 (Banco do Brasil); Supermercado (VA) usa 1.1.2.01.
 */
final class DeParaRealizado {

    record Regra(boolean entrada, String debito, String credito) {
    }

    private static final String BANCO = "1.1.1.01";
    private static final String VA = "1.1.2.01";

    private static final Map<String, Regra> REGRAS = Map.ofEntries(
            entrada("Salário / Renda Rafael", "4.1.1.01"),
            entrada("Salário / Renda Marisa", "4.1.1.02"),
            entrada("Rendas Extras / Venda VR", "4.2.1.01"),
            entrada("Rendimentos Financeiros", "4.3.1.01"),
            saida("Pensão Alimentícia", "3.2.1.01", BANCO),
            saida("Energia Elétrica", "3.1.2.01", BANCO),
            saida("Internet / Celular / Assinaturas", "3.1.3.01", BANCO),
            saida("Gás de Cozinha", "3.1.2.03", BANCO),
            saida("Combustível", "3.4.1.01", BANCO),
            saida("Gastos Variáveis — Transporte", "3.4.2.01", BANCO),
            saida("Seguro / Licenciamento Veículo", "3.4.1.02", BANCO),
            saida("PET", "3.5.1.01", BANCO),
            saida("Alimentação Complementar", "3.2.2.02", BANCO),
            saida("Supermercado (VA)", "3.2.2.01", VA),
            saida("Gastos Variáveis — Alimentação", "3.2.2.03", BANCO),
            saida("Despesas Pessoais — Rafael", "3.6.1.01", BANCO),
            saida("Despesas Pessoais — Marisa", "3.6.1.02", BANCO),
            saida("Gastos Variáveis — Lazer", "3.6.1.03", BANCO),
            saida("Saúde, Odonto e Medicamentos", "3.3.1.02", BANCO),
            saida("Plano de Saúde", "3.3.1.01", BANCO),
            saida("Gastos Variáveis — Saúde", "3.3.2.01", BANCO),
            saida("Juros e Encargos", "3.6.2.01", BANCO));

    /** Pagamento de dívida não entra pelo de-para: sem o contrato, o saldo dele se descolaria do BP. */
    static final String PAGAMENTO_DE_DIVIDA = chave("Pagamento / Amortização Dívida");

    private DeParaRealizado() {
    }

    static Optional<Regra> regra(String categoria) {
        return Optional.ofNullable(REGRAS.get(chave(categoria)));
    }

    static boolean ehEntrada(String tipo) {
        return chave(tipo).equals("entrada");
    }

    static boolean ehSaida(String tipo) {
        return chave(tipo).equals("saida");
    }

    /** "Despesas Pessoais - Marisa", "despesas pessoais — marisa" e "Despesas Pessoais–Marisa" são a mesma categoria. */
    static String chave(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", " ")
                .trim();
    }

    private static Map.Entry<String, Regra> entrada(String categoria, String receita) {
        return Map.entry(chave(categoria), new Regra(true, BANCO, receita));
    }

    private static Map.Entry<String, Regra> saida(String categoria, String despesa, String contrapartida) {
        return Map.entry(chave(categoria), new Regra(false, despesa, contrapartida));
    }
}
