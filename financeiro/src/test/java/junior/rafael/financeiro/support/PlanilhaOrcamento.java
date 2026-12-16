package junior.rafael.financeiro.support;

import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * Monta um .xlsx com o layout da aba 6_Orcamento_Fluxo_Anual (valores fictícios): A = conta, B = nome da conta,
 * C = subitem, D = nota explicativa, E = titularidade, F:Q = jan–dez, R = total. Títulos de seção, subtotais e
 * linhas TOTAL como na planilha real.
 */
public final class PlanilhaOrcamento {

    public static final String ABA = "6_Orcamento_Fluxo_Anual";
    private static final int COLUNA_JANEIRO = 5;

    private final XSSFWorkbook workbook = new XSSFWorkbook();
    private final XSSFSheet aba;
    private int proximaLinha = 0;

    public PlanilhaOrcamento() {
        workbook.createSheet("Dashboard").createRow(0).createCell(0).setCellValue("Painel");
        aba = workbook.createSheet(ABA);
        linha("ORÇAMENTO ANUAL & FLUXO DE CAIXA PROJETADO 2027 (12 MESES)");
        XSSFRow cabecalho = linha("Conta Contábil", "Nome da Conta / Rubrica", "Subitem / Especificação",
                "Nota Explicativa", "Titularidade");
        for (int m = 0; m < 12; m++) {
            cabecalho.createCell(COLUNA_JANEIRO + m).setCellValue(46388 + m * 30); // datas mal convertidas, como na planilha
        }
    }

    /** Cabeçalho de antes da padronização do Manual: C = descrição e meses a partir de D. */
    public static PlanilhaOrcamento layoutAntigo() {
        PlanilhaOrcamento p = new PlanilhaOrcamento();
        XSSFRow cabecalho = p.aba.getRow(1);
        cabecalho.createCell(2).setCellValue("Descrição / Nota Explicativa");
        cabecalho.createCell(3).setCellValue(46049);
        cabecalho.createCell(4).setCellValue(46079);
        return p;
    }

    public PlanilhaOrcamento secao(String codigo, String titulo) {
        linha(codigo, titulo, "—", "Título da seção", "COMUM");
        return this;
    }

    /** Subtotal de grupo: código sintético (4.1, 3.6, 1.2) na coluna A. */
    public PlanilhaOrcamento subtotal(String codigo, String titulo, double... valores) {
        meses(linha(codigo, titulo, "—", "Subtotal", "COMUM"), valores);
        return this;
    }

    /** Item com subitem: a rubrica é o subitem (coluna C); titularidade em branco fica com a da conta. */
    public PlanilhaOrcamento item(String conta, String rubrica, double... valores) {
        return item(conta, rubrica, null, valores);
    }

    public PlanilhaOrcamento item(String conta, String rubrica, String titularidade, double... valores) {
        meses(linha(conta, "Conta " + conta, rubrica, "Nota de " + rubrica, titularidade), valores);
        return this;
    }

    /** Item sem desdobramento: subitem "—" e a rubrica é o nome da conta (coluna B). */
    public PlanilhaOrcamento itemSemSubitem(String conta, String nomeDaConta, double... valores) {
        meses(linha(conta, nomeDaConta, "—", "Nota de " + nomeDaConta, "COMUM"), valores);
        return this;
    }

    public PlanilhaOrcamento total(String titulo, double... valores) {
        meses(linha("—", titulo, "—", "Soma", "COMUM"), valores);
        return this;
    }

    public static double[] todos(double valor) {
        double[] v = new double[12];
        Arrays.fill(v, valor);
        return v;
    }

    public byte[] bytes() {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            workbook.write(out);
            workbook.close();
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private XSSFRow linha(String... colunas) {
        XSSFRow row = aba.createRow(proximaLinha++);
        for (int i = 0; i < colunas.length; i++) {
            if (colunas[i] != null) row.createCell(i).setCellValue(colunas[i]);
        }
        return row;
    }

    private static void meses(XSSFRow row, double[] valores) {
        double total = 0;
        for (int m = 0; m < 12; m++) {
            row.createCell(COLUNA_JANEIRO + m).setCellValue(valores[m]);
            total += valores[m];
        }
        row.createCell(COLUNA_JANEIRO + 12).setCellValue(total);
    }
}
