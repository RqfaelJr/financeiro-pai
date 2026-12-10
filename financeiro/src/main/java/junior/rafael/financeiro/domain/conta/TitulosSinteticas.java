package junior.rafael.financeiro.domain.conta;

import java.util.Map;

/** Títulos das contas sintéticas do Plano de Contas Familiar (Anexo I, A1.1 e notas explicativas). */
public final class TitulosSinteticas {

    private static final Map<String, String> TITULOS = Map.ofEntries(
            Map.entry("1", "ATIVO"),
            Map.entry("1.1", "Ativo Circulante"),
            Map.entry("1.1.1", "Disponibilidades"),
            Map.entry("1.1.2", "Benefício Vale Alimentação"),
            Map.entry("1.2", "Ativo Não Circulante"),
            Map.entry("1.2.1", "Imobilizado"),
            Map.entry("1.2.2", "Previdência Privada"),
            Map.entry("2", "PASSIVO E PATRIMÔNIO LÍQUIDO"),
            Map.entry("2.1", "Passivo Circulante"),
            Map.entry("2.1.1", "Empréstimos e Consignados Curto Prazo"),
            Map.entry("2.1.2", "Cartões de Crédito a Pagar"),
            Map.entry("2.1.3", "Passivos em Atraso / Negociação"),
            Map.entry("2.2", "Passivo Não Circulante"),
            Map.entry("2.2.1", "Empréstimos e Renegociações Longo Prazo"),
            Map.entry("2.3", "Patrimônio Líquido"),
            Map.entry("2.3.1", "Balanço de Abertura"),
            Map.entry("2.3.2", "Resultado Acumulado"),
            Map.entry("2.3.3", "Reservas Não-Caixa"),
            Map.entry("3", "VARIAÇÕES PATRIMONIAIS DIMINUTIVAS"),
            Map.entry("3.1", "Despesas Fixas Obrigatórias e Utilidades"),
            Map.entry("3.1.1", "Pensões"),
            Map.entry("3.1.2", "Utilidades"),
            Map.entry("3.2", "Transporte e Veículos"),
            Map.entry("3.2.1", "Combustível"),
            Map.entry("3.2.2", "Seguro e Licenciamento"),
            Map.entry("3.3", "Manutenção Doméstica, PET e Alimentação"),
            Map.entry("3.3.1", "Animal de Estimação"),
            Map.entry("3.3.2", "Alimentação"),
            Map.entry("3.4", "Despesas Pessoais e Variáveis"),
            Map.entry("3.4.1", "Despesas Pessoais"),
            Map.entry("3.4.2", "Saúde"),
            Map.entry("3.5", "Encargos e Juros Financeiros"),
            Map.entry("3.5.1", "Juros e Encargos"),
            Map.entry("4", "VARIAÇÕES PATRIMONIAIS AUMENTATIVAS"),
            Map.entry("4.1", "Remuneração Ordinária"),
            Map.entry("4.1.1", "Salários ou Rendas"),
            Map.entry("4.2", "Rendas Extras e Sazonais"),
            Map.entry("4.2.1", "Rendas Extras"),
            Map.entry("4.3", "Receitas Financeiras"),
            Map.entry("4.3.1", "Rendimentos de Aplicações"),
            Map.entry("4.3.2", "Descontos Obtidos")
    );

    private TitulosSinteticas() {
    }

    public static String de(String codigo) {
        return TITULOS.getOrDefault(codigo, "Grupo " + codigo);
    }
}
