package junior.rafael.financeiro.periodo;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.PeriodosResponse;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.OrcamentoService;
import junior.rafael.financeiro.service.PeriodoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class FechamentoMensalTest {

    static final YearMonth JAN = YearMonth.of(2027, 1);
    static final YearMonth FEV = YearMonth.of(2027, 2);
    static final YearMonth MAR = YearMonth.of(2027, 3);

    @Autowired
    PeriodoService periodoService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    AberturaService aberturaService;
    @Autowired
    OrcamentoService orcamentoService;

    Conta banco;
    Conta folha;
    Conta salario;
    Conta energia;
    Conta emprestimos;

    @BeforeEach
    void plano() {
        banco = conta("1.1.1.01", "Banco do Brasil");
        folha = conta("1.1.3.01", "Folha de Pagamento a Liquidar (Conta Transitória)");
        salario = conta("4.1.1.01", "Salários — Rafael");
        energia = conta("3.1.2.01", "Energia Elétrica");
        emprestimos = conta("2.1.1.01", "Empréstimos");
    }

    @Test
    void mesFechadoBloqueiaCriarEditarEExcluir() {
        Lancamento luz = lancar(LocalDate.of(2027, 1, 10), energia, banco, "300.00");
        periodoService.fechar(JAN);

        assertRegra(() -> lancar(LocalDate.of(2027, 1, 20), energia, banco, "50.00"), "PERIODO_FECHADO");
        assertRegra(() -> lancamentoService.editar(luz.getId(), pedido(LocalDate.of(2027, 1, 10), energia, banco, "310.00")),
                "PERIODO_FECHADO");
        assertRegra(() -> lancamentoService.excluir(luz.getId()), "PERIODO_FECHADO");
        // Mover um lançamento de mês aberto para dentro do mês fechado também é bloqueado
        Lancamento fev = lancar(LocalDate.of(2027, 2, 5), energia, banco, "100.00");
        assertRegra(() -> lancamentoService.editar(fev.getId(), pedido(LocalDate.of(2027, 1, 31), energia, banco, "100.00")),
                "PERIODO_FECHADO");
        assertThat(lancar(LocalDate.of(2027, 2, 1), energia, banco, "10.00").getId()).isNotNull();
    }

    @Test
    void mesFechadoTravaASaldoInicialDaAbertura() {
        aberturaService.definirSaldoInicial(banco.getId(), Titularidade.COMUM, new BigDecimal("1500.00"));
        periodoService.fechar(JAN);

        assertRegra(() -> aberturaService.definirSaldoInicial(banco.getId(), Titularidade.COMUM, new BigDecimal("1600.00")),
                "PERIODO_FECHADO");
    }

    @Test
    void fechamentoExigeTransitoriaDaFolhaZerada() {
        // Folha creditada na transitória e só parte repassada ao banco: sobra saldo em 1.1.3.01
        lancar(LocalDate.of(2027, 1, 5), folha, salario, "6000.00");
        lancar(LocalDate.of(2027, 1, 5), banco, folha, "5000.00");

        assertRegra(() -> periodoService.fechar(JAN), "TRANSITORIA_COM_SALDO");

        lancar(LocalDate.of(2027, 1, 5), banco, folha, "1000.00");
        periodoService.fechar(JAN);
        assertThat(periodoService.estaFechado(LocalDate.of(2027, 1, 31))).isTrue();
    }

    @Test
    void mesesFechamEmOrdemEReabremDoUltimoParaTras() {
        assertRegra(() -> periodoService.fechar(FEV), "FECHAMENTO_FORA_DE_ORDEM");
        periodoService.fechar(JAN);
        periodoService.fechar(FEV);
        assertRegra(() -> periodoService.fechar(FEV), "PERIODO_JA_FECHADO");

        assertRegra(() -> periodoService.reabrir(JAN, "Corrigir a conta de luz"), "REABERTURA_FORA_DE_ORDEM");
        assertRegra(() -> periodoService.reabrir(FEV, "  "), "JUSTIFICATIVA_OBRIGATORIA");
        assertRegra(() -> periodoService.reabrir(FEV, "  Luz errada   "), "JUSTIFICATIVA_CURTA");
        assertRegra(() -> periodoService.reabrir(MAR, "Março ainda nem fechou"), "PERIODO_ABERTO");

        periodoService.reabrir(FEV, "Conta de luz lançada com valor errado");

        PeriodosResponse periodos = periodoService.listar();
        assertThat(periodos.fechados()).containsExactly("2027-01");
        assertThat(periodos.historico()).hasSize(3);
        assertThat(periodos.historico().get(0).acao()).isEqualTo("REABERTURA");
        assertThat(periodos.historico().get(0).justificativa()).isEqualTo("Conta de luz lançada com valor errado");
        assertThat(lancar(LocalDate.of(2027, 2, 10), energia, banco, "10.00").getId()).isNotNull();
    }

    @Test
    void estornoInverteAsPartidasNoMesAbertoESoUmaVez() {
        Lancamento luz = lancar(LocalDate.of(2027, 1, 10), energia, banco, "300.00");
        periodoService.fechar(JAN);

        assertRegra(() -> lancamentoService.estornar(luz.getId(), new EstornoRequest(LocalDate.of(2027, 1, 31), "x")),
                "PERIODO_FECHADO");
        assertRegra(() -> lancamentoService.estornar(luz.getId(), new EstornoRequest(LocalDate.of(2027, 2, 3), " ")),
                "MOTIVO_OBRIGATORIO");

        Lancamento estorno = lancamentoService.estornar(luz.getId(), new EstornoRequest(LocalDate.of(2027, 2, 3), "Valor errado"));

        assertThat(estorno.getOrigem()).isEqualTo(OrigemLancamento.ESTORNO);
        assertThat(estorno.getEstornoDe().getId()).isEqualTo(luz.getId());
        assertThat(estorno.getHistorico()).contains("Estorno").contains("Valor errado");
        assertThat(estorno.getPartidas()).extracting(p -> p.getConta().getCodigo() + p.getNatureza())
                .containsExactlyInAnyOrder("3.1.2.01C", "1.1.1.01D");
        assertThat(contaService.saldo("3.1.2.01", LocalDate.of(2027, 2, 28))).isEqualByComparingTo("0");
        assertRegra(() -> lancamentoService.estornar(luz.getId(), new EstornoRequest(LocalDate.of(2027, 2, 4), "de novo")),
                "JA_ESTORNADO");
        assertRegra(() -> lancamentoService.estornar(estorno.getId(), new EstornoRequest(LocalDate.of(2027, 2, 4), "x")),
                "ESTORNO_DE_ESTORNO");
    }

    @Test
    void estornoELancamentoEstornadoNaoSaoEditadosNemExcluidos() {
        Lancamento luz = lancar(LocalDate.of(2027, 2, 10), energia, banco, "300.00");
        Lancamento estorno = lancamentoService.estornar(luz.getId(), new EstornoRequest(LocalDate.of(2027, 2, 11), "Duplicado"));

        assertRegra(() -> lancamentoService.excluir(luz.getId()), "LANCAMENTO_ESTORNADO");
        assertRegra(() -> lancamentoService.editar(luz.getId(), pedido(LocalDate.of(2027, 2, 10), energia, banco, "1.00")),
                "LANCAMENTO_ESTORNADO");
        assertRegra(() -> lancamentoService.excluir(estorno.getId()), "LANCAMENTO_ESTORNADO");
    }

    @Test
    void estornoDePagamentoDeParcelaDevolveSaldoEParcelaAoContrato() {
        ContratoPassivo c = contratoService.criar(new ContratoRequest("Crédito Salário", null, emprestimos.getId(),
                Titularidade.RAFAEL, null, new BigDecimal("10000.00"), new BigDecimal("1000.00"), 12,
                new BigDecimal("6.81"), LocalDate.of(2027, 1, 1), StatusContrato.ATIVO, LocalDate.of(2027, 1, 1),
                null, null, false));
        List<BigDecimal> orcamentoAntes = orcamentoService.grade(2027, null).totais()
                .get(junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario.PARCELA_DIVIDA);
        Lancamento pagamento = contratoService.pagarParcela(c.getId(),
                new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), banco.getId(), null, null));
        assertThat(c.getParcelasAVencer()).isEqualTo(11);

        lancamentoService.estornar(pagamento.getId(), new EstornoRequest(LocalDate.of(2027, 1, 12), "Débito em duplicidade"));

        assertThat(contratoService.saldoAtual(c)).isEqualByComparingTo("10000.00");
        assertThat(c.getParcelasAVencer()).isEqualTo(12);
        assertThat(orcamentoService.grade(2027, null).totais()
                .get(junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario.PARCELA_DIVIDA)).isEqualTo(orcamentoAntes);
    }

    @Test
    void excluirPagamentoDeParcelaEmMesAbertoDevolveAParcela() {
        ContratoPassivo c = contratoService.criar(new ContratoRequest("Crédito Salário", null, emprestimos.getId(),
                Titularidade.RAFAEL, null, new BigDecimal("10000.00"), new BigDecimal("1000.00"), 12,
                new BigDecimal("6.81"), LocalDate.of(2027, 1, 1), StatusContrato.ATIVO, LocalDate.of(2027, 1, 1),
                null, null, false));
        Lancamento pagamento = contratoService.pagarParcela(c.getId(),
                new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), banco.getId(), null, null));

        lancamentoService.excluir(pagamento.getId());

        assertThat(c.getParcelasAVencer()).isEqualTo(12);
    }

    private void assertRegra(org.assertj.core.api.ThrowableAssert.ThrowingCallable acao, String codigo) {
        assertThatThrownBy(acao).isInstanceOf(RegraContabilException.class).hasFieldOrPropertyWithValue("codigo", codigo);
    }

    private Lancamento lancar(LocalDate data, Conta debito, Conta credito, String valor) {
        return lancamentoService.criar(pedido(data, debito, credito, valor));
    }

    private static LancamentoRequest pedido(LocalDate data, Conta debito, Conta credito, String valor) {
        return new LancamentoRequest(data, "Teste", Titularidade.COMUM, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor))));
    }

    private Conta conta(String codigo, String titulo) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.NAO_SE_APLICA, null, null));
    }
}
