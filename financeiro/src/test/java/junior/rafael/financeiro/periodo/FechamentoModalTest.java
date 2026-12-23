package junior.rafael.financeiro.periodo;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.RelogioDeTeste;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.exportacao.PacoteAuditoriaService;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.FechamentoRequest;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.PeriodosResponse;
import junior.rafael.financeiro.response.PreValidacaoFechamentoResponse;
import junior.rafael.financeiro.response.PreValidacaoFechamentoResponse.Verificacao;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.FechamentoService;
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

/** Modal de Fechamento: pré-validação (bloqueios e alertas), conciliação obrigatória e protocolo de auditoria. */
@IntegrationTest
class FechamentoModalTest {

    static final YearMonth JAN = YearMonth.of(2027, 1);
    static final YearMonth FEV = YearMonth.of(2027, 2);
    static final FechamentoRequest CONCILIADO = new FechamentoRequest(true, true);

    @Autowired
    FechamentoService fechamentoService;
    @Autowired
    PeriodoService periodoService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    PacoteAuditoriaService pacoteService;
    @Autowired
    RelogioDeTeste relogio;

    Conta banco;
    Conta folha;
    Conta salario;
    Conta mercado;

    @BeforeEach
    void plano() {
        banco = conta("1.1.1.01", "Banco do Brasil", false);
        folha = conta("1.1.3.01", "Folha de Pagamento a Liquidar (Conta Transitória)", false);
        salario = conta("4.1.1.01", "Salários — Rafael", false);
        mercado = conta("3.2.2.03", "Gastos Variáveis — Alimentação", true);
    }

    @AfterEach
    void relogioPadrao() {
        relogio.voltarAoPadrao();
    }

    @Test
    void mesEmAndamentoSoFechaAPartirDoUltimoDia() {
        relogio.hoje(LocalDate.of(2027, 1, 30));

        PreValidacaoFechamentoResponse v = fechamentoService.preValidacao(JAN);
        assertThat(v.podeFechar()).isFalse();
        assertThat(verificacao(v.bloqueios(), "DATA").detalhe()).contains("31/01/2027");
        assertRegra(() -> fechamentoService.fechar(JAN, CONCILIADO), "MES_EM_ANDAMENTO");
        assertRegra(() -> periodoService.fechar(JAN), "MES_EM_ANDAMENTO");

        relogio.hoje(LocalDate.of(2027, 1, 31));
        assertThat(fechamentoService.preValidacao(JAN).podeFechar()).isTrue();
        assertThat(fechamentoService.fechar(JAN, CONCILIADO)).startsWith("SCF-2027-01-");
    }

    @Test
    void mesEmOrdemComFolhaRepassadaPodeFecharSemAlertas() {
        lancar(LocalDate.of(2027, 1, 5), folha, salario, "5000.00");
        lancar(LocalDate.of(2027, 1, 5), banco, folha, "5000.00");
        lancar(LocalDate.of(2027, 1, 12), mercado, banco, "300.00");

        PreValidacaoFechamentoResponse v = fechamentoService.preValidacao(JAN);

        assertThat(v.podeFechar()).isTrue();
        assertThat(v.bloqueios()).extracting(Verificacao::codigo)
                .containsExactly("ORDEM", "DATA", "TRANSITORIA", "BALANCETE", "BP", "BO", "BF", "DFC");
        // Salário e teto ok; o CIM do mês não foi importado, então esse alerta fica pendente
        assertThat(v.alertas()).filteredOn(a -> !a.codigo().equals("CIM")).allMatch(Verificacao::ok);
        assertThat(verificacao(v.alertas(), "CIM").ok()).isFalse();
        assertThat(v.resumo().totalLancamentos()).isEqualTo(3);
        assertThat(v.resumo().passivoTotal()).isEqualByComparingTo("0");
        assertThat(v.resumo().saldoBanco()).isEqualByComparingTo("4700.00");
        assertThat(v.resumo().saldoTransitoria()).isEqualByComparingTo("0");
        assertThat(v.resumo().receitas()).isEqualByComparingTo("5000.00");
        assertThat(v.resumo().despesas()).isEqualByComparingTo("300.00");
    }

    @Test
    void transitoriaComSaldoEMesForaDeOrdemBloqueiam() {
        lancar(LocalDate.of(2027, 1, 5), folha, salario, "5000.00");
        lancar(LocalDate.of(2027, 1, 5), banco, folha, "4000.00");

        PreValidacaoFechamentoResponse jan = fechamentoService.preValidacao(JAN);
        assertThat(jan.podeFechar()).isFalse();
        assertThat(verificacao(jan.bloqueios(), "TRANSITORIA").detalhe()).contains("1000.00");
        assertRegra(() -> fechamentoService.fechar(JAN, CONCILIADO), "TRANSITORIA_COM_SALDO");

        PreValidacaoFechamentoResponse fev = fechamentoService.preValidacao(FEV);
        assertThat(verificacao(fev.bloqueios(), "ORDEM").ok()).isFalse();
        assertRegra(() -> fechamentoService.fechar(FEV, CONCILIADO), "FECHAMENTO_FORA_DE_ORDEM");
    }

    @Test
    void salarioNaoLancadoETetoEstouradoSoAlertam() {
        orcar(salario, "5000.00");
        orcar(mercado, "1600.00");
        lancar(LocalDate.of(2027, 1, 20), mercado, banco, "1700.00");

        PreValidacaoFechamentoResponse v = fechamentoService.preValidacao(JAN);

        assertThat(v.podeFechar()).isTrue();
        assertThat(verificacao(v.alertas(), "SALARIO").ok()).isFalse();
        assertThat(verificacao(v.alertas(), "SALARIO").detalhe()).contains("4.1.1.01");
        assertThat(verificacao(v.alertas(), "TETO_VARIAVEL").ok()).isFalse();
        assertThat(verificacao(v.alertas(), "TETO_VARIAVEL").detalhe()).contains("1700.00").contains("1600.00");
    }

    @Test
    void fecharExigeAsDuasConferenciasEGeraProtocoloNoHistoricoENoPacote() {
        assertRegra(() -> fechamentoService.fechar(JAN, null), "CONCILIACAO_OBRIGATORIA");
        assertRegra(() -> fechamentoService.fechar(JAN, new FechamentoRequest(true, false)), "CONCILIACAO_OBRIGATORIA");
        assertThat(periodoService.estaFechado(LocalDate.of(2027, 1, 31))).isFalse();

        String protocolo = fechamentoService.fechar(JAN, CONCILIADO);

        assertThat(protocolo).matches("SCF-2027-01-[0-9A-F]{6}");
        assertThat(periodoService.listar().historico().get(0).protocolo()).isEqualTo(protocolo);
        assertThat(pacoteService.pacote(2027, null).validacoes())
                .anySatisfy(val -> assertThat(val.indicador()).isEqualTo(protocolo));
        assertThat(pacoteService.pacote(2027, null).fechamentos())
                .singleElement().satisfies(e -> assertThat(e.protocolo()).isEqualTo(protocolo));

        periodoService.reabrir(JAN, "Conferir o extrato de janeiro");
        String outro = fechamentoService.fechar(JAN, CONCILIADO);
        assertThat(outro).isNotEqualTo(protocolo);
        // Nada se apaga: fechamento antigo, reabertura apontando o protocolo dele e o fechamento novo
        List<PeriodosResponse.Evento> historico = periodoService.listar().historico();
        assertThat(historico).extracting(PeriodosResponse.Evento::acao)
                .containsExactly("FECHAMENTO", "REABERTURA", "FECHAMENTO");
        assertThat(historico.get(0).protocolo()).isEqualTo(outro);
        assertThat(historico.get(1).protocoloAnterior()).isEqualTo(protocolo);
        assertThat(historico.get(2).protocolo()).isEqualTo(protocolo);
        assertThat(pacoteService.tabela("fechamentos", 2027, null).orElseThrow().csv())
                .contains(protocolo).contains(outro).contains("REABERTURA");
    }

    private static Verificacao verificacao(List<Verificacao> lista, String codigo) {
        return lista.stream().filter(v -> v.codigo().equals(codigo)).findFirst().orElseThrow();
    }

    private void assertRegra(org.assertj.core.api.ThrowableAssert.ThrowingCallable acao, String codigo) {
        assertThatThrownBy(acao).isInstanceOf(RegraContabilException.class).hasFieldOrPropertyWithValue("codigo", codigo);
    }

    private void orcar(Conta conta, String valor) {
        orcamentoService.criar(new ItemOrcamentoRequest(2027, conta.getId(), conta.getTitulo(), null, null, null,
                Collections.nCopies(12, new BigDecimal(valor)), "Orçamento do teste"));
    }

    private void lancar(LocalDate data, Conta debito, Conta credito, String valor) {
        lancamentoService.criar(new LancamentoRequest(data, "Teste", Titularidade.COMUM, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private Conta conta(String codigo, String titulo, boolean variavel) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, null, null, variavel));
    }
}
