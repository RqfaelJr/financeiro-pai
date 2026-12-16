package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lê a aba 6_Orcamento_Fluxo_Anual do .xlsx da planilha no layout do Manual (Seção 5.4, item 6.a.ii): A = conta
 * analítica, B = nome da conta, C = subitem ("—" quando não há), D = nota explicativa, E = titularidade, F:Q = jan–dez.
 * A rubrica do item é o subitem ou, sem ele, o nome da conta. As seções saem dos títulos "1. RECEITAS…", "2. DESPESAS FIXAS…", "3. PARCELAS…",
 * "4. GASTOS VARIÁVEIS…"; da seção 5 em diante não há mais orçamento.
 */
final class LeitorPlanilhaOrcamento {

    /** Título de seção usa "4.0.0.00"; conta analítica tem grupo diferente de zero. */
    private static final Pattern CODIGO_ANALITICA = Pattern.compile("[1-9]\\.[1-9]\\.\\d\\.\\d{2}");
    private static final Pattern TITULO_SECAO = Pattern.compile("^(\\d+)\\.\\s");
    private static final int COLUNA_SUBITEM = 2;
    private static final int COLUNA_NOTA = 3;
    private static final int COLUNA_TITULARIDADE = 4;
    private static final int COLUNA_JANEIRO = 5;
    private static final int ULTIMA_SECAO = 4;

    /** titularidade nula: a planilha não informou e vale a sugerida pela conta. */
    record Linha(int numero, int secao, String codigoConta, String rubrica, String descricao, Titularidade titularidade,
                 List<BigDecimal> valores) {
    }

    /** linhas das seções 1 a 4 e, por seção, a linha TOTAL da planilha (quando existe). */
    record Planilha(List<Linha> linhas, Map<Integer, List<BigDecimal>> totais) {
    }

    private LeitorPlanilhaOrcamento() {
    }

    static Planilha ler(byte[] xlsx) {
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(xlsx))) {
            return ler(abaDoOrcamento(workbook));
        } catch (RegraContabilException e) {
            throw e;
        } catch (Exception e) {
            throw new RegraContabilException("PLANILHA_INVALIDA",
                    "Arquivo não é um .xlsx legível (baixe a planilha em Arquivo → Fazer download → Microsoft Excel)");
        }
    }

    private static Sheet abaDoOrcamento(Workbook workbook) {
        for (Sheet aba : workbook) {
            if (normalizar(aba.getSheetName()).contains("orcamento")) {
                return aba;
            }
        }
        throw new RegraContabilException("PLANILHA_INVALIDA", "A planilha não tem a aba 6_Orcamento_Fluxo_Anual");
    }

    private static Planilha ler(Sheet aba) {
        List<Linha> linhas = new ArrayList<>();
        Map<Integer, List<BigDecimal>> totais = new HashMap<>();
        int secao = 0;
        for (Row row : aba) {
            String a = texto(row.getCell(0));
            String b = texto(row.getCell(1));
            if (normalizar(a).startsWith("conta contabil")) {
                exigirLayoutDoManual(row);
                continue;
            }
            boolean contaAnalitica = CODIGO_ANALITICA.matcher(a).matches();
            Matcher titulo = TITULO_SECAO.matcher(b);
            if (!contaAnalitica && titulo.find()) {
                secao = Integer.parseInt(titulo.group(1));
                if (secao > ULTIMA_SECAO) {
                    break;
                }
                continue;
            }
            if (secao == 0) {
                continue;
            }
            if (contaAnalitica) {
                String subitem = texto(row.getCell(COLUNA_SUBITEM));
                String rubrica = subitem.isEmpty() || subitem.equals("—") ? b : subitem;
                linhas.add(new Linha(row.getRowNum() + 1, secao, a, rubrica, nuloSeVazio(texto(row.getCell(COLUNA_NOTA))),
                        titularidade(row), meses(row)));
            } else if (normalizar(b).startsWith("total")) {
                // Só a primeira: depois do TOTAL (D) vem o TOTAL SAÍDAS OPERACIONAIS (E = B + C + D)
                totais.putIfAbsent(secao, meses(row));
            }
        }
        return new Planilha(linhas, totais);
    }

    /** Cabeçalho de outro layout (ex.: meses em D:O, de antes da padronização) desalinharia todas as colunas. */
    private static void exigirLayoutDoManual(Row cabecalho) {
        if (!normalizar(texto(cabecalho.getCell(COLUNA_TITULARIDADE))).startsWith("titularidade")) {
            throw new RegraContabilException("PLANILHA_INVALIDA", "Cabeçalho da aba de orçamento (linha "
                    + (cabecalho.getRowNum() + 1) + ") fora do layout do Manual: esperado A = Conta Contábil, B = Nome da Conta, "
                    + "C = Subitem, D = Nota Explicativa, E = Titularidade e F:Q = jan–dez");
        }
    }

    private static Titularidade titularidade(Row row) {
        String valor = normalizar(texto(row.getCell(COLUNA_TITULARIDADE))).toUpperCase(Locale.ROOT);
        if (valor.isEmpty() || valor.equals("—")) {
            return null;
        }
        try {
            return Titularidade.valueOf(valor);
        } catch (IllegalArgumentException e) {
            throw invalido(row, texto(row.getCell(COLUNA_TITULARIDADE)));
        }
    }

    private static String nuloSeVazio(String texto) {
        return texto.isEmpty() || texto.equals("—") ? null : texto;
    }

    private static List<BigDecimal> meses(Row row) {
        List<BigDecimal> valores = new ArrayList<>();
        for (int m = 0; m < 12; m++) {
            valores.add(valor(row, row.getCell(COLUNA_JANEIRO + m)));
        }
        return valores;
    }

    private static BigDecimal valor(Row row, Cell cell) {
        if (cell == null) {
            return BigDecimal.ZERO.setScale(2);
        }
        CellType tipo = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        return switch (tipo) {
            case NUMERIC -> BigDecimal.valueOf(cell.getNumericCellValue()).setScale(2, RoundingMode.HALF_EVEN);
            case BLANK -> BigDecimal.ZERO.setScale(2);
            case STRING -> numeroDeTexto(row, cell.getStringCellValue());
            default -> throw invalido(row, cell.toString());
        };
    }

    private static BigDecimal numeroDeTexto(Row row, String texto) {
        String limpo = texto.replace("R$", "").replace(" ", "").replace(" ", "").trim();
        if (limpo.isEmpty() || limpo.equals("-")) {
            return BigDecimal.ZERO.setScale(2);
        }
        if (limpo.contains(",")) {
            limpo = limpo.replace(".", "").replace(",", ".");
        }
        try {
            return new BigDecimal(limpo).setScale(2, RoundingMode.HALF_EVEN);
        } catch (NumberFormatException e) {
            throw invalido(row, texto);
        }
    }

    private static RegraContabilException invalido(Row row, String valor) {
        return new RegraContabilException("PLANILHA_INVALIDA",
                "Linha " + (row.getRowNum() + 1) + " da aba de orçamento: valor inválido \"" + valor + "\"");
    }

    /** Texto da célula; números (subtotais que o Sheets converteu em data) viram "". */
    private static String texto(Cell cell) {
        if (cell == null) {
            return "";
        }
        CellType tipo = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        return tipo == CellType.STRING ? cell.getStringCellValue().trim() : "";
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
