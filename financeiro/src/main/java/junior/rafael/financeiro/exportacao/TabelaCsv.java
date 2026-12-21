package junior.rafael.financeiro.exportacao;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tabela simples para o CSV do pacote de auditoria: colunas = componentes dos records. Formato: separador ";", UTF-8
 * com BOM, decimal com vírgula sem milhar, datas ISO, nulo = vazio, aspas quando o texto tem ";", aspas ou quebra de
 * linha.
 */
public record TabelaCsv(String nome, List<String> colunas, List<List<Object>> linhas) {

    private static final String QUADRO = "quadro";

    /** Linha avulsa de um demonstrativo (total, selo ou indicador). */
    public record Item(String titulo, Object valor) {
    }

    public static TabelaCsv de(String nome, List<? extends Record> registros, Class<? extends Record> tipo) {
        List<String> colunas = componentes(tipo);
        List<List<Object>> linhas = registros.stream().map(r -> valores(r, colunas)).toList();
        return new TabelaCsv(nome, colunas, linhas);
    }

    /** Primeira coluna "quadro"; as demais são a união dos componentes, na ordem em que aparecem. */
    public static TabelaCsv deQuadros(String nome, Map<String, List<? extends Record>> quadros) {
        Set<String> uniao = new LinkedHashSet<>();
        quadros.values().forEach(rs -> rs.forEach(r -> uniao.addAll(componentes(r.getClass()))));
        List<String> colunas = new ArrayList<>();
        colunas.add(QUADRO);
        colunas.addAll(uniao);
        List<List<Object>> linhas = new ArrayList<>();
        quadros.forEach((quadro, registros) -> registros.forEach(r -> {
            List<Object> linha = new ArrayList<>();
            linha.add(quadro);
            linha.addAll(valores(r, colunas.subList(1, colunas.size())));
            linhas.add(linha);
        }));
        return new TabelaCsv(nome, colunas, linhas);
    }

    /** Os componentes de um record (indicadores, totais) como itens título/valor. */
    public static List<Item> itens(Record r) {
        return componentes(r.getClass()).stream().map(c -> new Item(c, valor(r, c))).toList();
    }

    public String csv() {
        StringBuilder sb = new StringBuilder("﻿");
        sb.append(String.join(";", colunas)).append("\r\n");
        for (List<Object> linha : linhas) {
            sb.append(linha.stream().map(TabelaCsv::celula).collect(Collectors.joining(";"))).append("\r\n");
        }
        return sb.toString();
    }

    private static String celula(Object v) {
        if (v == null) {
            return "";
        }
        if (v instanceof java.util.Collection<?> || v instanceof Record) {
            throw new IllegalArgumentException("Célula de CSV não aceita lista nem registro: " + v);
        }
        String texto = v instanceof BigDecimal b ? b.toPlainString().replace('.', ',') : v.toString();
        // Texto que começa com = + - @ viraria fórmula no Excel ("-Tarifa", "+PIX"); números negativos ficam como estão
        if (v instanceof String && !texto.isEmpty() && "=+-@\t\r".indexOf(texto.charAt(0)) >= 0) {
            texto = "'" + texto;
        }
        if (texto.contains(";") || texto.contains("\"") || texto.contains("\n") || texto.contains("\r")) {
            return "\"" + texto.replace("\"", "\"\"") + "\"";
        }
        return texto;
    }

    private static List<String> componentes(Class<?> tipo) {
        List<String> nomes = new ArrayList<>();
        for (RecordComponent c : tipo.getRecordComponents()) {
            nomes.add(c.getName());
        }
        return nomes;
    }

    private static List<Object> valores(Record r, List<String> colunas) {
        List<Object> v = new ArrayList<>();
        for (String c : colunas) {
            v.add(valor(r, c));
        }
        return v;
    }

    /** Valor do componente; nulo quando o record não tem esse componente. */
    private static Object valor(Record r, String componente) {
        for (RecordComponent c : r.getClass().getRecordComponents()) {
            if (c.getName().equals(componente)) {
                try {
                    // Records de teste ou de outro pacote podem não ser públicos
                    c.getAccessor().setAccessible(true);
                    return c.getAccessor().invoke(r);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        return null;
    }
}
