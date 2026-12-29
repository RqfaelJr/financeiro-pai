package junior.rafael.financeiro.domain.conta;

import java.util.Map;

/** Títulos das contas sintéticas do Plano de Contas Familiar (Anexo I, A1.1 e notas explicativas; PCF v1.6). */
public final class TitulosSinteticas {

    private static final Map<String, String> TITULOS = Map.ofEntries(
            Map.entry("1", "ATIVO"),
            Map.entry("1.1", "Ativo Circulante"),
            Map.entry("1.1.1", "Disponibilidades"),
            Map.entry("1.1.2", "Benefício Vale Alimentação"),
            Map.entry("1.1.3", "Contas Transitórias Operacionais"),
            Map.entry("1.1.4", "Despesas Antecipadas / Assinaturas Pagas"),
            Map.entry("1.1.5", "Aplicações Financeiras — Recursos de Terceiros"),
            Map.entry("1.2", "Ativo Não Circulante"),
            Map.entry("1.2.1", "Imobilizado"),
            Map.entry("1.2.2", "Previdência Privada"),
            Map.entry("2", "PASSIVO E PATRIMÔNIO LÍQUIDO"),
            Map.entry("2.1", "Passivo Circulante"),
            Map.entry("2.1.1", "Empréstimos e Consignados Curto Prazo"),
            Map.entry("2.1.2", "Cartões de Crédito a Pagar"),
            Map.entry("2.1.3", "Passivos em Atraso / Negociação"),
            Map.entry("2.1.4", "Depósitos e Valores de Terceiros a Restituir"),
            Map.entry("2.1.5", "Fornecedores e Contas a Pagar"),
            Map.entry("2.2", "Passivo Não Circulante"),
            Map.entry("2.2.1", "Empréstimos e Renegociações Longo Prazo"),
            Map.entry("2.3", "Patrimônio Líquido"),
            Map.entry("2.3.1", "Balanço de Abertura"),
            Map.entry("2.3.2", "Resultado Acumulado"),
            Map.entry("2.3.3", "Reservas Não-Caixa"),
            Map.entry("3", "VARIAÇÕES PATRIMONIAIS DIMINUTIVAS"),
            Map.entry("3.1", "Habitação, Utilidades e Comunicações"),
            Map.entry("3.1.1", "Moradia"),
            Map.entry("3.1.2", "Utilidades"),
            Map.entry("3.1.3", "Comunicações"),
            Map.entry("3.2", "Obrigações Legais e Alimentação Básica"),
            Map.entry("3.2.1", "Pensões"),
            Map.entry("3.2.2", "Alimentação"),
            Map.entry("3.3", "Saúde Familiar, Medicamentos e Cuidados"),
            Map.entry("3.3.1", "Assistência à Saúde"),
            Map.entry("3.3.2", "Gastos Variáveis — Saúde"),
            Map.entry("3.4", "Transporte e Mobilidade"),
            Map.entry("3.4.1", "Combustível e Veículo"),
            Map.entry("3.4.2", "Gastos Variáveis — Transporte"),
            Map.entry("3.5", "Manutenção Doméstica e PET"),
            Map.entry("3.5.1", "Animal de Estimação"),
            Map.entry("3.6", "Despesas Pessoais, Lazer e Encargos"),
            Map.entry("3.6.1", "Despesas Pessoais e Lazer"),
            Map.entry("3.6.2", "Juros e Encargos"),
            Map.entry("3.7", "Educação e Desenvolvimento"),
            Map.entry("3.7.1", "Educação Escolar"),
            Map.entry("3.7.2", "Desenvolvimento Profissional"),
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
