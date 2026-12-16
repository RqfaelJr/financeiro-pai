package junior.rafael.financeiro.orcamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.ImportacaoOrcamentoResultado;
import junior.rafael.financeiro.importacao.ImportacaoOrcamentoService;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.response.OrcamentoResponse;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.OrcamentoService;
import junior.rafael.financeiro.support.PlanilhaOrcamento;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;

import static junior.rafael.financeiro.support.PlanilhaOrcamento.todos;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class ImportacaoOrcamentoTest {

    @Autowired
    ImportacaoOrcamentoService importacao;
    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContratoService contratoService;

    Conta emprestimos;

    @BeforeEach
    void plano() {
        conta("4.1.1.01", "Salários — Rafael", Titularidade.RAFAEL);
        conta("4.2.1.01", "Rendas Extras", null);
        conta("3.1.3.01", "Telecomunicações", Titularidade.COMUM);
        conta("3.6.1.01", "Despesas Pessoais — Rafael", Titularidade.RAFAEL);
        contaService.criar(new ContaRequest("3.6.1.03", "Lazer & Diversos", ClassificacaoDfc.OPERACIONAL, null, null, true));
        conta("1.2.2.01", "Previdência Privada", Titularidade.RAFAEL);
        emprestimos = conta("2.1.1.01", "Empréstimos", Titularidade.RAFAEL);
    }

    /** Valores fictícios; extras: 13º em abril (1.000) e venda mensal (100). */
    static PlanilhaOrcamento planilha() {
        double[] decimo = new double[12];
        decimo[3] = 1000;
        double[] extras = todos(100);
        extras[3] = 1100;
        return new PlanilhaOrcamento()
                .secao("4.0.0.00", "1. RECEITAS LÍQUIDAS (CLASSE 4 — VPA)")
                .subtotal("4.1", "Remuneração Ordinária", todos(5000))
                .item("4.1.1.01", "Salários ou Rendas — Rafael", todos(5000))
                .subtotal("4.2", "Rendas Extras e Sazonais", extras)
                .item("4.2.1.01", "13º Salário", decimo)
                .item("4.2.1.01", "Venda de benefício", todos(100))
                .total("TOTAL RECEITAS LÍQUIDAS (A)", sem(todos(5100), 3, 6100))
                .secao("3.0.0.00", "2. DESPESAS FIXAS OBRIGATÓRIAS (CLASSE 3 — VPD)")
                .subtotal("3.1", "Habitação, Utilidades e Comunicações", todos(170))
                .item("3.1.3.01", "Internet", todos(120))
                .item("3.1.3.01", "Recarga celular", todos(50))
                .subtotal("1.2", "Previdência Privada e Investimentos Patrimoniais", todos(300))
                .item("1.2.2.01", "Previdência — Aporte", todos(300))
                .total("TOTAL DESPESAS FIXAS (B)", todos(470))
                .secao("2.0.0.00", "3. PARCELAS MÍNIMAS DE DÍVIDAS (NORMA 1: MÉTODO AVALANCHE)")
                .item("2.1.1.01", "Empréstimo X", todos(200))
                .total("TOTAL PARCELAS MÍNIMAS DÍVIDAS (C)", todos(200))
                .secao("3.0.0.00", "4. GASTOS VARIÁVEIS (TETO RÍGIDO - NORMA 3: MÁX. R$ 1.600/MÊS)")
                .item("3.6.1.03", "Gastos Variáveis — Lazer", todos(400))
                .total("TOTAL GASTOS VARIÁVEIS (TETO) (D)", todos(400))
                .total("TOTAL SAÍDAS OPERACIONAIS (E = B + C + D)", todos(1070))
                .secao("—", "5. DEMONSTRATIVO DE RESULTADO ORÇAMENTÁRIO (REGIME DE COMPETÊNCIA)")
                .item("4.1.1.01", "Linha que não é orçamento", todos(999))
                .secao("4.0.0.00", "1. Receitas Líquidas Realizadas")
                .item("4.1.1.01", "Realizado", todos(888));
    }

    @Test
    void importaItensDasSecoes124ComGrupoETitularidadeDaConta() {
        ImportacaoOrcamentoResultado r = importacao.importar(2027, planilha().bytes(), false);

        assertThat(r.itensCriados()).isEqualTo(7);
        OrcamentoResponse grade = orcamentoService.grade(2027, null);
        assertThat(grade.itens()).filteredOn(i -> i.id() != null).hasSize(7);
        ItemOrcamentoResponse salario = item(grade, "Salários ou Rendas — Rafael");
        assertThat(salario.grupo()).isEqualTo(GrupoOrcamentario.RECEITA_ORDINARIA);
        assertThat(salario.titularidade()).isEqualTo(Titularidade.RAFAEL);
        assertThat(item(grade, "13º Salário").grupo()).isEqualTo(GrupoOrcamentario.RENDA_EXTRA);
        assertThat(item(grade, "13º Salário").titularidade()).isEqualTo(Titularidade.COMUM);
        assertThat(item(grade, "13º Salário").valores().get(3)).isEqualByComparingTo("1000");
        assertThat(item(grade, "Internet").grupo()).isEqualTo(GrupoOrcamentario.DESPESA_FIXA_SAUDE);
        assertThat(item(grade, "Previdência — Aporte").grupo()).isEqualTo(GrupoOrcamentario.APORTE_PREVIDENCIA);
        assertThat(item(grade, "Gastos Variáveis — Lazer").grupo()).isEqualTo(GrupoOrcamentario.GASTO_VARIAVEL);
        assertThat(grade.itens()).noneMatch(i -> "Linha que não é orçamento".equals(i.rubrica()) || "Realizado".equals(i.rubrica()));
        // Dotação inicial não é alteração
        assertThat(orcamentoService.alteracoes(2027)).isEmpty();
    }

    @Test
    void parcelasDaPlanilhaSaoSoConferidasContraOsContratos() {
        contratoService.criar(new ContratoRequest("Empréstimo X", null, emprestimos.getId(), Titularidade.RAFAEL, null,
                new BigDecimal("5000.00"), new BigDecimal("150.00"), 46, new BigDecimal("1.50"), LocalDate.of(2027, 1, 1),
                StatusContrato.ATIVO, LocalDate.of(2027, 1, 1), null, null, false));

        ImportacaoOrcamentoResultado r = importacao.importar(2027, planilha().bytes(), false);

        assertThat(orcamentoService.grade(2027, null).itens())
                .noneMatch(i -> i.id() != null && i.grupo() == GrupoOrcamentario.PARCELA_DIVIDA);
        assertThat(r.avisos()).anyMatch(a -> a.contains("Parcelas") && a.contains("200") && a.contains("150"));
    }

    @Test
    void simularNaoGrava() {
        ImportacaoOrcamentoResultado r = importacao.importar(2027, planilha().bytes(), true);

        assertThat(r.simulacao()).isTrue();
        assertThat(r.itensCriados()).isEqualTo(7);
        assertThat(orcamentoService.grade(2027, null).itens()).isEmpty();
    }

    @Test
    void reimportarNaoDuplicaERegistraAlteracaoDoQueMudou() {
        importacao.importar(2027, planilha().bytes(), false);

        ImportacaoOrcamentoResultado igual = importacao.importar(2027, planilha().bytes(), false);
        assertThat(igual.itensCriados()).isZero();
        assertThat(igual.itensAlterados()).isZero();

        PlanilhaOrcamento mudada = new PlanilhaOrcamento()
                .secao("3.0.0.00", "2. DESPESAS FIXAS OBRIGATÓRIAS (CLASSE 3 — VPD)")
                .item("3.1.3.01", "Internet", sem(todos(120), 11, 150))
                .total("TOTAL DESPESAS FIXAS (B)", sem(todos(120), 11, 150));
        ImportacaoOrcamentoResultado r = importacao.importar(2027, mudada.bytes(), false);

        assertThat(r.itensAlterados()).isEqualTo(1);
        assertThat(orcamentoService.grade(2027, null).itens()).filteredOn(i -> i.id() != null).hasSize(7);
        assertThat(orcamentoService.alteracoes(2027)).singleElement().satisfies(a -> {
            assertThat(a.valorAnterior()).isEqualByComparingTo("120");
            assertThat(a.valorNovo()).isEqualByComparingTo("150");
            assertThat(a.dataVigencia()).isEqualTo(LocalDate.of(2027, 12, 1));
            assertThat(a.motivo()).isEqualTo("Reimportação da planilha");
        });
    }

    @Test
    void totalDaSecaoDiferenteDaSomaDosItensBloqueiaTudo() {
        PlanilhaOrcamento errada = new PlanilhaOrcamento()
                .secao("4.0.0.00", "1. RECEITAS LÍQUIDAS (CLASSE 4 — VPA)")
                .item("4.1.1.01", "Salário", todos(5000))
                .total("TOTAL RECEITAS LÍQUIDAS (A)", todos(5100));

        assertThatThrownBy(() -> importacao.importar(2027, errada.bytes(), false))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "TOTAL_DIVERGENTE");
        assertThat(orcamentoService.grade(2027, null).itens()).isEmpty();
    }

    @Test
    void contaForaDoPlanoBloqueiaTudo() {
        PlanilhaOrcamento errada = new PlanilhaOrcamento()
                .secao("4.0.0.00", "1. RECEITAS LÍQUIDAS (CLASSE 4 — VPA)")
                .item("4.1.1.01", "Salário", todos(5000))
                .item("4.9.9.99", "Inexistente", todos(1))
                .total("TOTAL RECEITAS LÍQUIDAS (A)", todos(5001));

        assertThatThrownBy(() -> importacao.importar(2027, errada.bytes(), false))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "CONTA_INEXISTENTE")
                .hasMessageContaining("4.9.9.99");
        assertThat(orcamentoService.grade(2027, null).itens()).isEmpty();
    }

    @Test
    void gastoVariavelEmContaFixaApontaALinha() {
        PlanilhaOrcamento errada = new PlanilhaOrcamento()
                .secao("3.0.0.00", "4. GASTOS VARIÁVEIS (TETO RÍGIDO - NORMA 3: MÁX. R$ 1.600/MÊS)")
                .item("3.6.1.01", "Gastos Variáveis — Lazer", todos(400))
                .total("TOTAL GASTOS VARIÁVEIS (TETO) (D)", todos(400));

        assertThatThrownBy(() -> importacao.importar(2027, errada.bytes(), false))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "GRUPO_INVALIDO")
                .hasMessageContaining("Linha 4")
                .hasMessageContaining("3.6.1.01");
    }

    @Test
    void semSubitemARubricaEONomeDaContaEATitularidadeVemDaColunaE() {
        PlanilhaOrcamento planilha = new PlanilhaOrcamento()
                .secao("4.0.0.00", "1. RECEITAS LÍQUIDAS (CLASSE 4 — VPA)")
                .itemSemSubitem("4.2.1.01", "Rendas Extras Sazonais", todos(100))
                .item("4.1.1.01", "Salário", "MARISA", todos(5000))
                .total("TOTAL RECEITAS LÍQUIDAS (A)", todos(5100));

        importacao.importar(2027, planilha.bytes(), false);

        OrcamentoResponse grade = orcamentoService.grade(2027, null);
        ItemOrcamentoResponse extras = item(grade, "Rendas Extras Sazonais");
        assertThat(extras.descricao()).isEqualTo("Nota de Rendas Extras Sazonais");
        assertThat(extras.titularidade()).isEqualTo(Titularidade.COMUM);
        assertThat(item(grade, "Salário").titularidade()).isEqualTo(Titularidade.MARISA);
    }

    @Test
    void layoutAnteriorAoManualERecusado() {
        PlanilhaOrcamento antiga = PlanilhaOrcamento.layoutAntigo()
                .secao("4.0.0.00", "1. RECEITAS LÍQUIDAS (CLASSE 4 — VPA)")
                .item("4.1.1.01", "Salário", todos(5000));
        // Some a coluna E do cabeçalho, como na planilha de antes da padronização
        byte[] xlsx = antiga.bytes();

        assertThatThrownBy(() -> importacao.importar(2027, xlsx, false))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "PLANILHA_INVALIDA")
                .hasMessageContaining("layout do Manual");
    }

    @Test
    void arquivoSemAbaDeOrcamentoERecusado() {
        assertThatThrownBy(() -> importacao.importar(2027, "não é xlsx".getBytes(), false))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "PLANILHA_INVALIDA");
    }

    private static double[] sem(double[] valores, int mes, double novo) {
        valores[mes] = novo;
        return valores;
    }

    private static ItemOrcamentoResponse item(OrcamentoResponse grade, String rubrica) {
        return grade.itens().stream().filter(i -> rubrica.equals(i.rubrica())).findFirst().orElseThrow();
    }

    private Conta conta(String codigo, String titulo, Titularidade titular) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.NAO_SE_APLICA, null, titular));
    }
}
