package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.domain.cim.LinhaCim;
import junior.rafael.financeiro.exception.RegraContabilException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Lê o CIM no formato imutável do MGS v1.9, 4.4.1: UTF-8 sem BOM, separador ";", ponto decimal e exatamente as 16
 * colunas do cabeçalho oficial, nesta ordem. Diferente do LeitorCsv, não tolera variações: o arquivo vem de sistema.
 */
final class LeitorCim {

    static final List<String> CABECALHO = List.of("mes_referencia", "modo_calculo", "saldo_inicial",
            "receita_salario_liquido", "receita_extras", "resgate_reserva", "total_receitas", "total_despesas_pessoais",
            "cota_mensal", "repasse_previsto", "pix_efetivamente_transferido", "ajuste_conciliacao", "saldo_final",
            "status_mes", "data_fechamento", "justificativa_reabertura");
    private static final Pattern DECIMAL = Pattern.compile("-?\\d+(\\.\\d{1,2})?");
    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private LeitorCim() {
    }

    static List<LinhaCim> ler(String conteudo) {
        if (conteudo == null || conteudo.isBlank()) {
            throw invalido("arquivo vazio");
        }
        if (conteudo.startsWith("﻿")) {
            throw invalido("o arquivo tem BOM; o CIM é UTF-8 sem BOM");
        }
        String[] linhas = conteudo.split("\\r?\\n");
        List<String> cabecalho = List.of(linhas[0].trim().split(";", -1));
        if (!cabecalho.equals(CABECALHO)) {
            throw invalido("cabeçalho diferente das 16 colunas oficiais (" + String.join(";", CABECALHO) + ")");
        }
        List<LinhaCim> lidas = new ArrayList<>();
        for (int i = 1; i < linhas.length; i++) {
            if (linhas[i].isBlank()) {
                continue;
            }
            lidas.add(linha(i + 1, linhas[i]));
        }
        if (lidas.isEmpty()) {
            throw invalido("nenhum mês no arquivo");
        }
        return lidas;
    }

    private static LinhaCim linha(int numero, String texto) {
        String[] c = texto.split(";", -1);
        if (c.length != CABECALHO.size()) {
            throw invalido("linha " + numero + " com " + c.length + " colunas (esperadas 16)");
        }
        BigDecimal pix = valor(numero, "pix_efetivamente_transferido", c[10]);
        if (pix == null) {
            throw invalido("linha " + numero + " sem pix_efetivamente_transferido");
        }
        return new LinhaCim(numero, mes(numero, c[0]), vazioNulo(c[1]), valor(numero, "saldo_inicial", c[2]),
                valor(numero, "receita_salario_liquido", c[3]), valor(numero, "receita_extras", c[4]),
                valor(numero, "resgate_reserva", c[5]), valor(numero, "total_receitas", c[6]),
                valor(numero, "total_despesas_pessoais", c[7]), valor(numero, "cota_mensal", c[8]),
                valor(numero, "repasse_previsto", c[9]), pix, valor(numero, "ajuste_conciliacao", c[11]),
                valor(numero, "saldo_final", c[12]), vazioNulo(c[13]), data(numero, c[14]), vazioNulo(c[15]),
                texto.trim());
    }

    /** "2027-01", "2027-01-01" ou "01/2027". */
    private static LocalDate mes(int numero, String texto) {
        String t = texto.trim();
        try {
            if (t.matches("\\d{4}-\\d{2}")) {
                return YearMonth.parse(t).atDay(1);
            }
            if (t.matches("\\d{4}-\\d{2}-\\d{2}")) {
                return LocalDate.parse(t).withDayOfMonth(1);
            }
            if (t.matches("\\d{2}/\\d{4}")) {
                return YearMonth.of(Integer.parseInt(t.substring(3)), Integer.parseInt(t.substring(0, 2))).atDay(1);
            }
        } catch (java.time.DateTimeException e) {
            // cai no erro abaixo
        }
        throw invalido("linha " + numero + ": mes_referencia \"" + t + "\" inválido (use AAAA-MM)");
    }

    private static LocalDate data(int numero, String texto) {
        String t = texto.trim();
        if (t.isEmpty()) {
            return null;
        }
        try {
            return t.contains("/") ? LocalDate.parse(t, DATA_BR) : LocalDate.parse(t.length() > 10 ? t.substring(0, 10) : t);
        } catch (DateTimeParseException e) {
            throw invalido("linha " + numero + ": data_fechamento \"" + t + "\" inválida");
        }
    }

    /** Ponto decimal obrigatório (0.00); vírgula é recusada. Vazio = não informado. */
    private static BigDecimal valor(int numero, String coluna, String texto) {
        String t = texto.trim();
        if (t.isEmpty()) {
            return null;
        }
        if (!DECIMAL.matcher(t).matches()) {
            throw invalido("linha " + numero + ": " + coluna + " = \"" + t + "\" fora do formato 0.00 (ponto decimal)");
        }
        return new BigDecimal(t);
    }

    private static String vazioNulo(String texto) {
        return texto.trim().isEmpty() ? null : texto.trim();
    }

    private static RegraContabilException invalido(String detalhe) {
        return new RegraContabilException("CIM_INVALIDO", "CIM fora do formato oficial: " + detalhe);
    }
}
