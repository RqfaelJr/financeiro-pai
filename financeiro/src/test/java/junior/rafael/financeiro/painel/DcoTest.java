package junior.rafael.financeiro.painel;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.RelogioDeTeste;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.DcoResponse;
import junior.rafael.financeiro.response.DcoResponse.Categoria;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.DcoService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.OrcamentoService;
import junior.rafael.financeiro.service.PeriodoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** DCO nativo (MGS v1.9, 4.3.2): KPIs, semáforo, comprometido, DDR e conciliação rápida, com o relógio em 18/03/2027. */
@IntegrationTest
class DcoTest {

    static final YearMonth MAR = YearMonth.of(2027, 3);

    @Autowired
    DcoService dcoService;
    @Autowired
    ContaService contaService;
    @Autowired
    AberturaService aberturaService;
    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    PeriodoService periodoService;
    @Autowired
    RelogioDeTeste relogio;

    Conta banco, salario, mercado, luz;
    Lancamento compraMercado;

    @BeforeEach
    void marco() {
        relogio.hoje(LocalDate.of(2027, 3, 18));
        banco = conta("1.1.1.01", "Banco do Brasil", false);
        salario = conta("4.1.1.01", "Salários — Rafael", false);
        mercado = conta("3.2.2.03", "Gastos Variáveis — Alimentação", true);
        luz = conta("3.1.2.01", "Energia Elétrica", false);
        Conta emprestimos = conta("2.1.1.01", "Empréstimos e Consignados", false);
        aberturaService.definirSaldoInicial(banco.getId(), Titularidade.COMUM, new BigDecimal("1000.00"));
        orcar(salario, "5000.00");
        orcar(mercado, "1000.00");
        orcar(luz, "300.00");
        contratoService.criar(new ContratoRequest("Banco", null, emprestimos.getId(), Titularidade.RAFAEL, null,
                new BigDecimal("6000.00"), new BigDecimal("500.00"), 12, new BigDecimal("1.50"), LocalDate.of(2027, 1, 1),
                StatusContrato.ATIVO, LocalDate.of(2027, 1, 1), null, null, false));

        lancar(LocalDate.of(2027, 3, 5), banco, salario, "5000.00");
        compraMercado = lancar(LocalDate.of(2027, 3, 10), mercado, banco, "950.00");
        lancar(LocalDate.of(2027, 3, 12), luz, banco, "100.00");
    }

    @AfterEach
    void relogioPadrao() {
        relogio.voltarAoPadrao();
    }

    @Test
    void kpisSeguemAsFormulasDoMgs() {
        DcoResponse d = dcoService.painel(MAR, null, "TODAS");

        assertThat(d.ritmoLinear()).isEqualByComparingTo("58.1"); // 18 de 31 dias
        DcoResponse.Kpis k = d.kpis();
        assertThat(k.despesaOrcada()).isEqualByComparingTo("1800.00"); // mercado + luz + parcela do contrato
        assertThat(k.despesaRealizada()).isEqualByComparingTo("1050.00");
        assertThat(k.despesaComprometida()).isEqualByComparingTo("500.00"); // parcela de março ainda não paga
        assertThat(k.saldoDisponivel()).isEqualByComparingTo("250.00");
        assertThat(k.execucaoDespesa()).isEqualByComparingTo("86.1");
        assertThat(k.receitaRealizada()).isEqualByComparingTo("5000.00");
        assertThat(k.resultado()).isEqualByComparingTo("3950.00");
        assertThat(k.caixaLivre()).isEqualByComparingTo("4950.00");
        assertThat(k.disponibilidadeLiquida()).isEqualByComparingTo("4450.00");
        assertThat(k.pendencias()).isEqualTo(3);
        assertThat(d.ytd()).hasSize(3);
        assertThat(d.ytd().get(2).receitaAcumulada()).isEqualByComparingTo("5000.00");
        assertThat(d.ddr()).extracting(DcoResponse.Destinacao::destinacao)
                .containsExactly("Caixa Livre", "Vale Alimentação", "Recursos de Terceiros");
    }

    @Test
    void semaforoPorCategoriaEFiltroDeNatureza() {
        List<Categoria> categorias = dcoService.painel(MAR, null, "TODAS").categorias();

        assertThat(categoria(categorias, "3.2.2.03").semaforo()).isEqualTo("VERMELHO"); // 95% > 90%
        assertThat(categoria(categorias, "3.1.2.01").semaforo()).isEqualTo("VERDE"); // 33,3%
        assertThat(categoria(categorias, "2.1.1.01").comprometido()).isEqualByComparingTo("500.00");
        // Fixa até o orçado cumpre a meta: a parcela em 100% (comprometida) fica verde
        assertThat(categoria(categorias, "2.1.1.01").execucao()).isEqualByComparingTo("100.0");
        assertThat(categoria(categorias, "2.1.1.01").semaforo()).isEqualTo("VERDE");

        DcoResponse variaveis = dcoService.painel(MAR, null, "VARIAVEIS");
        assertThat(variaveis.categorias()).extracting(Categoria::codigoConta).containsExactly("3.2.2.03");
        assertThat(variaveis.kpis().despesaOrcada()).isEqualByComparingTo("1000.00");
    }

    @Test
    void variavelAcimaDoRitmoMaisQuinzeFicaAmarela() {
        // 60% executado com ritmo de 40%: abaixo de 75%, mas variável acima de ritmo + 15
        assertThat(DcoService.semaforo(new BigDecimal("60"), new BigDecimal("40"), "Variável")[0]).isEqualTo("AMARELO");
        assertThat(DcoService.semaforo(new BigDecimal("60"), new BigDecimal("40"), "Fixa")[0]).isEqualTo("VERDE");
        assertThat(DcoService.semaforo(new BigDecimal("101"), new BigDecimal("40"), "Fixa")[1]).isEqualTo("Estourada");
        assertThat(DcoService.semaforo(new BigDecimal("100"), new BigDecimal("40"), "Fixa")[0]).isEqualTo("VERDE");
        assertThat(DcoService.semaforo(new BigDecimal("95"), new BigDecimal("40"), "Fixa")[0]).isEqualTo("VERDE");
        assertThat(DcoService.semaforo(new BigDecimal("95"), new BigDecimal("40"), "Variável")[0]).isEqualTo("VERMELHO");
    }

    @Test
    void mesPassadoNaoTemComprometido() {
        relogio.hoje(LocalDate.of(2027, 4, 10));

        DcoResponse d = dcoService.painel(MAR, null, "TODAS");

        assertThat(d.ritmoLinear()).isEqualByComparingTo("100");
        assertThat(d.kpis().despesaComprometida()).isEqualByComparingTo("0");
    }

    @Test
    void conciliacaoRapidaTiraDasPendenciasESegueATravaDoMes() {
        lancamentoService.conciliar(compraMercado.getId(), true);

        DcoResponse d = dcoService.painel(MAR, null, "TODAS");
        assertThat(d.kpis().pendencias()).isEqualTo(2);
        assertThat(d.maioresLancamentos()).filteredOn(l -> l.id().equals(compraMercado.getId()))
                .singleElement().satisfies(l -> assertThat(l.conciliado()).isTrue());

        relogio.hoje(LocalDate.of(2027, 3, 31));
        for (int m = 1; m <= 3; m++) {
            periodoService.fechar(YearMonth.of(2027, m));
        }
        assertThatThrownBy(() -> lancamentoService.conciliar(compraMercado.getId(), false))
                .isInstanceOf(RegraContabilException.class).hasFieldOrPropertyWithValue("codigo", "PERIODO_FECHADO");
    }

    private static Categoria categoria(List<Categoria> categorias, String codigo) {
        return categorias.stream().filter(c -> c.codigoConta().equals(codigo)).findFirst().orElseThrow();
    }

    private void orcar(Conta conta, String valor) {
        orcamentoService.criar(new ItemOrcamentoRequest(2027, conta.getId(), conta.getTitulo(), null, null, null,
                Collections.nCopies(12, new BigDecimal(valor)), "Orçamento do teste"));
    }

    private Lancamento lancar(LocalDate data, Conta debito, Conta credito, String valor) {
        return lancamentoService.criar(new LancamentoRequest(data, "Teste", Titularidade.COMUM, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private Conta conta(String codigo, String titulo, boolean variavel) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, null, null, variavel));
    }
}
