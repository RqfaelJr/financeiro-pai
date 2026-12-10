package junior.rafael.financeiro.support;

import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * Monta um .xlsx com o layout da aba 6_Orcamento_Fluxo_Anual (valores fictícios): A = conta, B = rubrica,
 * C = descrição, D:O = jan–dez, P = total. Títulos de seção, subtotais e linhas TOTAL como na planilha real.
 */
public final class PlanilhaOrcamento {

    public static final String ABA = "6_Orcamento_Fluxo_Anual";

    private final XSSFWorkbook workbook = new XSSFWorkbook();
    private final XSSFSheet aba;
    private int proximaLinha = 0;

    public PlanilhaOrcamento() {
        workbook.createSheet("Dashboard").createRow(0).createCell(0).setCellValue("Painel");
        aba = workbook.createSheet(ABA);
        linha("ORÇAMENTO ANUAL & FLUXO DE CAIXA PROJETADO 2027 (12 MESES)", null, null);
        XSSFRow cabecalho = aba.createRow(proximaLinha++);
        cabecalho.createCell(0).setCellValue("Conta Contábil");
        cabecalho.createCell(1).setCellValue("Nome da Conta / Rubrica");
        cabecalho.createCell(2).setCellValue("Descrição / Nota Explicativa");
        for (int m = 0; m < 12; m++) {
            cabecalho.createCell(3 + m).setCellValue(46049 + m * 30); // datas mal convertidas, como na planilha
        }
    }

    public PlanilhaOrcamento secao(String codigo, String titulo) {
        linha(codigo, titulo, null);
        return this;
    }

    /** Subtotal de grupo: a coluna A vira número (o Sheets converte "4.1" em data). */
    public PlanilhaOrcamento subtotal(String titulo, double... valores) {
        XSSFRow row = aba.createRow(proximaLinha++);
        row.createCell(0).setCellValue(46026);
        row.createCell(1).setCellValue(titulo);
        meses(row, valores);
        return this;
    }

    public PlanilhaOrcamento item(String conta, String rubrica, double... valores) {
        XSSFRow row = linha(conta, rubrica, "Nota de " + rubrica);
        meses(row, valores);
        return this;
    }

    public PlanilhaOrcamento total(String titulo, double... valores) {
        XSSFRow row = linha("—", titulo, "Soma");
        meses(row, valores);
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

    private XSSFRow linha(String a, String b, String c) {
        XSSFRow row = aba.createRow(proximaLinha++);
        if (a != null) row.createCell(0).setCellValue(a);
        if (b != null) row.createCell(1).setCellValue(b);
        if (c != null) row.createCell(2).setCellValue(c);
        return row;
    }

    private static void meses(XSSFRow row, double[] valores) {
        double total = 0;
        for (int m = 0; m < 12; m++) {
            row.createCell(3 + m).setCellValue(valores[m]);
            total += valores[m];
        }
        row.createCell(15).setCellValue(total);
    }
}
