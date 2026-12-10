package junior.rafael.financeiro.orcamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.response.AlteracaoOrcamentariaResponse;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.response.OrcamentoResponse;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.OrcamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class OrcamentoServiceTest {

    static final LocalDate CARGA = LocalDate.of(2027, 1, 1);

    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    ContaService contaService;

    Conta banco;
    Conta emprestimosRafael;
    Conta consignadoMarisa;
    Conta atrasados;
    Conta salario;
    Conta saude;
    Conta passivo;

    @BeforeEach
    void plano() {
        banco = conta("1.1.1.01", "Banco do Brasil", null);
        emprestimosRafael = conta("2.1.1.01", "Empréstimos Rafael", Titularidade.RAFAEL);
        consignadoMarisa = conta("2.1.1.02", "Consignado Marisa", Titularidade.MARISA);
        atrasados = conta("2.1.3.01", "Passivos em atraso", Titularidade.RAFAEL);
        salario = conta("4.1.1.01", "Salários — Rafael", Titularidade.RAFAEL);
        saude = conta("3.4.2.01", "Saúde, Odontologia e Medicamentos", Titularidade.COMUM);
        passivo = emprestimosRafael;
    }

    @Test
    void renegociacaoBbEntraEmMaio2027EPesaOAnoCheioEm2028() {
        contrato("Renegociação BB", emprestimosRafael, Titularidade.RAFAEL, "1390.90", 80, LocalDate.of(2027, 5, 1),
                StatusContrato.CARENCIA_FUTURA);

        List<BigDecimal> em2027 = parcelas(orcamentoService.grade(2027, null));
        assertThat(em2027.subList(0, 4)).allSatisfy(v -> assertThat(v).isEqualByComparingTo("0"));
        assertThat(em2027.subList(4, 12)).allSatisfy(v -> assertThat(v).isEqualByComparingTo("1390.90"));

        List<BigDecimal> em2028 = parcelas(orcamentoService.grade(2028, null));
        assertThat(em2028).hasSize(12).allSatisfy(v -> assertThat(v).isEqualByComparingTo("1390.90"));
    }

    @Test
    void consignadoMarisaTerminaEmDezembro2027() {
        contrato("Consignado BB Marisa", consignadoMarisa, Titularidade.MARISA, "786.02", 12, LocalDate.of(2027, 1, 1),
                StatusContrato.ATIVO);

        assertThat(parcelas(orcamentoService.grade(2027, null)))
                .hasSize(12).allSatisfy(v -> assertThat(v).isEqualByComparingTo("786.02"));
        assertThat(parcelas(orcamentoService.grade(2028, null)))
                .allSatisfy(v -> assertThat(v).isEqualByComparingTo("0"));
    }

    @Test
    void dividaEmAtrasoFicaForaDasParcelasDoOrcamento() {
        contrato("Cooperforte", atrasados, Titularidade.RAFAEL, "0", 0, null, StatusContrato.ATRASADO_ACORDO);

        OrcamentoResponse grade = orcamentoService.grade(2027, null);

        assertThat(grade.itens()).noneMatch(i -> i.grupo() == GrupoOrcamentario.PARCELA_DIVIDA);
    }

    @Test
    void pagarUmaParcelaNaoMudaOOrcamento() {
        ContratoPassivo c = contrato("Crédito Salário", emprestimosRafael, Titularidade.RAFAEL, "524.22", 3,
                LocalDate.of(2027, 1, 1), StatusContrato.ATIVO);
        List<BigDecimal> antes = parcelas(orcamentoService.grade(2027, null));

        contratoService.pagarParcela(c.getId(), new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), banco.getId(),
                new BigDecimal("100.00"), new BigDecimal("424.22")));

        assertThat(parcelas(orcamentoService.grade(2027, null))).isEqualTo(antes);
        assertThat(antes.subList(0, 3)).allSatisfy(v -> assertThat(v).isEqualByComparingTo("524.22"));
        assertThat(antes.subList(3, 12)).allSatisfy(v -> assertThat(v).isEqualByComparingTo("0"));
    }

    @Test
    void parcelasDoFiltroDeTitularSaoSoAsDoTitular() {
        contrato("Crédito Salário", emprestimosRafael, Titularidade.RAFAEL, "524.22", 46, LocalDate.of(2027, 1, 1),
                StatusContrato.ATIVO);
        contrato("Consignado BB Marisa", consignadoMarisa, Titularidade.MARISA, "786.02", 12, LocalDate.of(2027, 1, 1),
                StatusContrato.ATIVO);

        assertThat(parcelas(orcamentoService.grade(2027, Titularidade.MARISA)).get(0)).isEqualByComparingTo("786.02");
        assertThat(parcelas(orcamentoService.grade(2027, null)).get(0)).isEqualByComparingTo("1310.24");
    }

    @Test
    void itemCriadoPelaTelaRegistraAlteracoesAPartirDeZero() {
        Conta farmacia = contaService.criar(new ContaRequest("3.4.2.03", "Farmácia eventual", ClassificacaoDfc.OPERACIONAL,
                null, Titularidade.COMUM, true));
        ItemOrcamentoResponse item = orcamentoService.criar(new ItemOrcamentoRequest(2027, farmacia.getId(),
                "Farmácia eventual", null, null, null, meses("150.00"), "Teto de farmácia"));

        assertThat(item.titularidade()).isEqualTo(Titularidade.COMUM); // sugerida pela conta
        assertThat(item.grupo()).isEqualTo(GrupoOrcamentario.GASTO_VARIAVEL); // a conta é de gasto variável
        List<AlteracaoOrcamentariaResponse> alteracoes = orcamentoService.alteracoes(2027);
        assertThat(alteracoes).hasSize(12).allSatisfy(a -> {
            assertThat(a.valorAnterior()).isEqualByComparingTo("0");
            assertThat(a.valorNovo()).isEqualByComparingTo("150.00");
            assertThat(a.motivo()).isEqualTo("Teto de farmácia");
        });
    }

    @Test
    void editarRegistraUmaAlteracaoPorMesAlteradoComVigenciaNoMes() {
        ItemOrcamentoResponse item = orcamentoService.criar(new ItemOrcamentoRequest(2027, salario.getId(),
                "Salário líquido", null, null, null, meses("6000.00"), "Dotação"));
        int jaRegistradas = orcamentoService.alteracoes(2027).size();
        List<BigDecimal> novos = new ArrayList<>(meses("6000.00"));
        novos.set(4, new BigDecimal("6500.00"));
        novos.set(5, new BigDecimal("6500.00"));

        ItemOrcamentoResponse editado = orcamentoService.editar(item.id(), new ItemOrcamentoRequest(2027, salario.getId(),
                "Salário líquido", null, Titularidade.RAFAEL, null, novos, "Reajuste em maio"));

        assertThat(editado.grupo()).isEqualTo(GrupoOrcamentario.RECEITA_ORDINARIA);
        assertThat(editado.total()).isEqualByComparingTo("73000.00");
        List<AlteracaoOrcamentariaResponse> novas = orcamentoService.alteracoes(2027).stream()
                .filter(a -> "Reajuste em maio".equals(a.motivo())).toList();
        assertThat(novas).hasSize(2);
        assertThat(novas).extracting(AlteracaoOrcamentariaResponse::dataVigencia)
                .containsExactlyInAnyOrder(LocalDate.of(2027, 5, 1), LocalDate.of(2027, 6, 1));
        assertThat(orcamentoService.alteracoes(2027)).hasSize(jaRegistradas + 2);
    }

    @Test
    void editarValoresSemMotivoERecusado() {
        ItemOrcamentoResponse item = orcamentoService.criar(new ItemOrcamentoRequest(2027, salario.getId(),
                "Salário líquido", null, null, null, meses("6000.00"), "Dotação"));

        assertThatThrownBy(() -> orcamentoService.editar(item.id(), new ItemOrcamentoRequest(2027, salario.getId(),
                "Salário líquido", null, null, null, meses("7000.00"), " ")))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "MOTIVO_OBRIGATORIO");
    }

    @Test
    void parcelaDeDividaNaoEItemDigitado() {
        assertThatThrownBy(() -> orcamentoService.criar(new ItemOrcamentoRequest(2027, passivo.getId(),
                "Parcela", null, null, null, meses("100.00"), "teste")))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "GRUPO_INVALIDO");
    }

    @Test
    void tetoVariavelSoEmContaDeGastoVariavel() {
        assertThatThrownBy(() -> orcamentoService.criar(new ItemOrcamentoRequest(2027, saude.getId(),
                "Farmácia", null, null, GrupoOrcamentario.GASTO_VARIAVEL, meses("100.00"), "teste")))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "GRUPO_INVALIDO");
    }

    @Test
    void receitaNaoPodeSerGastoVariavel() {
        assertThatThrownBy(() -> orcamentoService.criar(new ItemOrcamentoRequest(2027, salario.getId(),
                "Salário", null, null, GrupoOrcamentario.GASTO_VARIAVEL, meses("100.00"), "teste")))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "GRUPO_INVALIDO");
    }

    @Test
    void mesmaRubricaNaMesmaContaEExercicioERecusada() {
        orcamentoService.criar(new ItemOrcamentoRequest(2027, saude.getId(), "Medicamentos", null, null, null,
                meses("850.00"), "Dotação"));

        assertThatThrownBy(() -> orcamentoService.criar(new ItemOrcamentoRequest(2027, saude.getId(), "Medicamentos",
                null, null, null, meses("850.00"), "Dotação")))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "RUBRICA_DUPLICADA");
    }

    @Test
    void resultadoMensalEReceitasMenosDespesas() {
        orcamentoService.criar(new ItemOrcamentoRequest(2027, salario.getId(), "Salário", null, null, null,
                meses("6000.00"), "Dotação"));
        orcamentoService.criar(new ItemOrcamentoRequest(2027, saude.getId(), "Medicamentos", null, null, null,
                meses("850.00"), "Dotação"));
        contrato("Crédito Salário", emprestimosRafael, Titularidade.RAFAEL, "524.22", 46, LocalDate.of(2027, 1, 1),
                StatusContrato.ATIVO);

        OrcamentoResponse grade = orcamentoService.grade(2027, null);

        assertThat(grade.resultado()).hasSize(12).allSatisfy(v -> assertThat(v).isEqualByComparingTo("4625.78"));
        assertThat(grade.totais().get(GrupoOrcamentario.DESPESA_FIXA_SAUDE).get(0)).isEqualByComparingTo("850.00");
    }

    private List<BigDecimal> parcelas(OrcamentoResponse grade) {
        return grade.totais().get(GrupoOrcamentario.PARCELA_DIVIDA);
    }

    private static List<BigDecimal> meses(String valor) {
        return Collections.nCopies(12, new BigDecimal(valor));
    }

    private Conta conta(String codigo, String titulo, Titularidade titular) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.NAO_SE_APLICA, null, titular));
    }

    private ContratoPassivo contrato(String credor, Conta conta, Titularidade titular, String parcela, int parcelas,
                                     LocalDate inicio, StatusContrato status) {
        return contratoService.criar(new ContratoRequest(credor, null, conta.getId(), titular, null,
                new BigDecimal("10000.00"), new BigDecimal(parcela), parcelas, new BigDecimal("1.50"), inicio, status,
                CARGA, null, null, false));
    }
}
