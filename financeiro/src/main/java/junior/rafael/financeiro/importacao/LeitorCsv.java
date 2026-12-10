package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.ContaImportada;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.ContratoImportado;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.LancamentoImportado;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Converte um CSV UTF-8 (separador ";", aspas para campos com ";") no pedaço correspondente do pacote de carga.
 * Aceita valores "1.234,56" ou "1234.56" e datas "dd/MM/aaaa" ou "aaaa-MM-dd". A linha 1 é o cabeçalho.
 */
final class LeitorCsv {

    private static final DateTimeFormatter DATA_BR = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private LeitorCsv() {
    }

    static PacoteCargaInicial pacote(TipoCsv tipo, String conteudo) {
        List<Linha> linhas = linhas(conteudo);
        return switch (tipo) {
            case PLANO_CONTAS -> new PacoteCargaInicial(null, contas(linhas), List.of(), List.of());
            case INVENTARIO_PASSIVOS -> new PacoteCargaInicial(null, List.of(), contratos(linhas), List.of());
            case LANCAMENTOS -> new PacoteCargaInicial(null, List.of(), List.of(), lancamentos(linhas));
            case REALIZADO -> new PacoteCargaInicial(null, List.of(), List.of(), realizado(linhas));
        };
    }

    private static List<ContaImportada> contas(List<Linha> linhas) {
        exigir(linhas, "codigo", "titulo");
        return linhas.stream().map(l -> new ContaImportada(l.texto("codigo"), l.texto("titulo"), l.texto("titularidade"),
                l.texto("classificacaoDfc"), l.texto("regime"), l.valor("saldoInicial"),
                sim(l.texto("gastoVariavel")))).toList();
    }

    /** "sim", "s", "true", "x" ou "1" = verdadeiro; vazio = não informado. */
    private static Boolean sim(String texto) {
        if (texto == null) {
            return null;
        }
        return List.of("sim", "s", "true", "x", "1").contains(texto.trim().toLowerCase(Locale.ROOT));
    }

    private static List<ContratoImportado> contratos(List<Linha> linhas) {
        exigir(linhas, "id", "credor", "saldoDevedor", "status");
        return linhas.stream().map(l -> new ContratoImportado(l.texto("id"), l.texto("credor"), l.texto("contrato"),
                l.texto("titularidade"), l.valor("saldoDevedor"), l.valor("valorParcela"), l.inteiro("parcelasAVencer"),
                l.valor("taxaJurosMensal", "taxaJurosMensalPct"), l.texto("inicioCarencia"), l.texto("status"),
                l.texto("codigoConta"), l.texto("formaDebito", "Forma de Débito"))).toList();
    }

    private static List<LancamentoImportado> lancamentos(List<Linha> linhas) {
        exigir(linhas, "idExterno", "dataCompetencia", "contaDebito", "contaCredito", "valor");
        return linhas.stream().map(l -> new LancamentoImportado(l.texto("idExterno"), l.data("dataCompetencia"),
                l.texto("titularidade"), l.texto("categoria"), l.texto("contaDebito"), l.texto("contaCredito"),
                l.texto("historico", "descricao"), l.valor("valor"))).toList();
    }

    /** Aba Realizado: Tipo + Categoria viram débito e crédito pelo de-para; o titular sai da conta de receita/despesa. */
    private static List<LancamentoImportado> realizado(List<Linha> linhas) {
        exigir(linhas, "ID_Lancamento", "Data", "Tipo", "Categoria", "Valor");
        return linhas.stream().map(l -> {
            String categoria = l.texto("Categoria");
            if (DeParaRealizado.chave(categoria).equals(DeParaRealizado.PAGAMENTO_DE_DIVIDA)) {
                throw l.erro("Pagamento / Amortização Dívida precisa do contrato: lance pelo botão Pagar parcela");
            }
            DeParaRealizado.Regra regra = DeParaRealizado.regra(categoria)
                    .orElseThrow(() -> l.erro("categoria fora do de-para: \"" + categoria + "\""));
            String tipo = l.texto("Tipo");
            boolean confere = regra.entrada() ? DeParaRealizado.ehEntrada(tipo) : DeParaRealizado.ehSaida(tipo);
            if (!confere) {
                throw l.erro("Tipo \"" + tipo + "\" não combina com a categoria \"" + categoria + "\"");
            }
            BigDecimal valor = l.valor("Valor");
            String descricao = l.texto("Descricao");
            String observacao = l.texto("Observacoes");
            String historico = observacao == null ? descricao : (descricao == null ? observacao : descricao + " — " + observacao);
            return new LancamentoImportado(l.texto("ID_Lancamento"), l.data("Data"), null, categoria,
                    regra.debito(), regra.credito(), historico, valor == null ? null : valor.abs());
        }).toList();
    }

    private static void exigir(List<Linha> linhas, String... colunas) {
        if (linhas.isEmpty()) {
            return;
        }
        for (String coluna : colunas) {
            if (!linhas.get(0).campos().containsKey(chave(coluna))) {
                throw new RegraContabilException("CSV_INVALIDO", "Coluna obrigatória ausente no cabeçalho: " + coluna);
            }
        }
    }

    private static List<Linha> linhas(String conteudo) {
        List<List<String>> registros = registros(conteudo.startsWith("﻿") ? conteudo.substring(1) : conteudo);
        if (registros.isEmpty()) {
            return List.of();
        }
        List<String> cabecalho = registros.get(0).stream().map(LeitorCsv::chave).toList();
        List<Linha> linhas = new ArrayList<>();
        for (int i = 1; i < registros.size(); i++) {
            List<String> valores = registros.get(i);
            if (valores.stream().allMatch(String::isBlank)) {
                continue;
            }
            Map<String, String> campos = new HashMap<>();
            for (int c = 0; c < cabecalho.size(); c++) {
                campos.put(cabecalho.get(c), c < valores.size() ? valores.get(c).trim() : "");
            }
            linhas.add(new Linha(i + 1, campos));
        }
        return linhas;
    }

    /** Divide em registros e campos respeitando aspas (inclusive ";" e quebras de linha dentro delas). */
    private static List<List<String>> registros(String texto) {
        List<List<String>> registros = new ArrayList<>();
        List<String> atual = new ArrayList<>();
        StringBuilder campo = new StringBuilder();
        boolean entreAspas = false;
        for (int i = 0; i < texto.length(); i++) {
            char ch = texto.charAt(i);
            if (entreAspas) {
                if (ch == '"' && i + 1 < texto.length() && texto.charAt(i + 1) == '"') {
                    campo.append('"');
                    i++;
                } else if (ch == '"') {
                    entreAspas = false;
                } else {
                    campo.append(ch);
                }
            } else if (ch == '"') {
                entreAspas = true;
            } else if (ch == ';') {
                atual.add(campo.toString());
                campo.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < texto.length() && texto.charAt(i + 1) == '\n') {
                    i++;
                }
                atual.add(campo.toString());
                campo.setLength(0);
                registros.add(atual);
                atual = new ArrayList<>();
            } else {
                campo.append(ch);
            }
        }
        if (campo.length() > 0 || !atual.isEmpty()) {
            atual.add(campo.toString());
            registros.add(atual);
        }
        return registros;
    }

    /** Cabeçalho sem acento, caixa, espaço ou "_": "Saldo_Inicial" e "saldoInicial" são a mesma coluna. */
    private static String chave(String nome) {
        return Normalizer.normalize(nome.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replaceAll("[\\s_]", "").toLowerCase(Locale.ROOT);
    }

    private record Linha(int numero, Map<String, String> campos) {

        String texto(String... colunas) {
            for (String coluna : colunas) {
                String v = campos.get(chave(coluna));
                if (v != null && !v.isBlank()) {
                    return v;
                }
            }
            return null;
        }

        BigDecimal valor(String... colunas) {
            String v = texto(colunas);
            if (v == null) {
                return null;
            }
            String limpo = v.replace("R$", "").replace(" ", "");
            if (limpo.contains(",")) {
                limpo = limpo.replace(".", "").replace(",", ".");
            }
            try {
                return new BigDecimal(limpo);
            } catch (NumberFormatException e) {
                throw invalido(colunas[0], v);
            }
        }

        Integer inteiro(String coluna) {
            BigDecimal v = valor(coluna);
            try {
                return v == null ? null : v.intValueExact();
            } catch (ArithmeticException e) {
                throw invalido(coluna, texto(coluna));
            }
        }

        LocalDate data(String coluna) {
            String v = texto(coluna);
            if (v == null) {
                return null;
            }
            try {
                return v.contains("/") ? LocalDate.parse(v, DATA_BR) : LocalDate.parse(v);
            } catch (DateTimeParseException e) {
                throw invalido(coluna, v);
            }
        }

        RegraContabilException erro(String motivo) {
            return new RegraContabilException("CSV_INVALIDO", "CSV linha " + numero + ": " + motivo);
        }

        private RegraContabilException invalido(String coluna, String valor) {
            return new RegraContabilException("CSV_INVALIDO", "CSV linha " + numero + ", coluna " + coluna + ": valor inválido \"" + valor + "\"");
        }
    }
}
