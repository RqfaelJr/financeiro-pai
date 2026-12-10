package junior.rafael.financeiro.painel;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.RadarResponse;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.OrcamentoService;
import junior.rafael.financeiro.service.RadarService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class RadarTest {

    static final LocalDate CARGA = LocalDate.of(2027, 1, 1);
    static final LocalDate MEIO_DE_JANEIRO = LocalDate.of(2027, 1, 15);

    @Autowired
    RadarService radarService;
    @Autowired
    ContaService contaService;
    @Autowired
    AberturaService aberturaService;
    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    MockMvc mvc;

    Conta banco;
    Conta va;
    Conta salario;
    Conta luz;
    Conta saude;
    Conta lazer;
    Conta mercadoVa;
    Conta emprestimos;
    Conta atrasados;
    ContratoPassivo emprestimo;

    @BeforeEach
    void dados() {
        banco = conta("1.1.1.01", "Banco do Brasil", null);
        va = conta("1.1.2.01", "Cartão VA", Regime.BENEFICIO_VA);
        salario = conta("4.1.1.01", "Salários — Rafael", null);
        luz = conta("3.1.2.01", "Energia Elétrica", null);
        saude = conta("3.4.2.01", "Saúde", null);
        lazer = conta("3.4.1.01", "Despesas Pessoais", null);
        mercadoVa = conta("3.3.2.02", "Supermercado — VA", Regime.BENEFICIO_VA);
        emprestimos = conta("2.1.1.01", "Empréstimos", null);
        atrasados = conta("2.1.3.01", "Passivos em atraso", null);

        aberturaService.definirSaldoInicial(banco.getId(), Titularidade.COMUM, new BigDecimal("1000.00"));
        aberturaService.definirSaldoInicial(va.getId(), Titularidade.COMUM, new BigDecimal("600.00"));
        emprestimo = contrato("Crédito Salário", emprestimos, "1000.00", 12, StatusContrato.ATIVO);
        contrato("Cooperforte", atrasados, "0", 0, StatusContrato.ATRASADO_ACORDO);

        orcar(salario, "5000.00");
        orcar(luz, "300.00");
        lancar(LocalDate.of(2027, 1, 5), banco, salario, "5200.00");  // realizado acima do previsto
        lancar(LocalDate.of(2027, 1, 10), luz, banco, "100.00");      // realizado abaixo do previsto
        lancar(LocalDate.of(2027, 1, 11), lazer, banco, "50.00");     // gasto sem orçamento
        lancar(LocalDate.of(2027, 1, 12), mercadoVa, va, "200.00");   // pago com VA: fora do caixa livre
    }

    @Test
    void mesCorrenteUsaOMaiorEntrePrevistoERealizadoEOsSeguintesOPrevisto() {
        RadarResponse radar = radarService.radar(MEIO_DE_JANEIRO);

        assertThat(radar.saldoInicial()).isEqualByComparingTo("1000.00"); // banco, sem o VA
        assertThat(radar.meses()).extracting(RadarResponse.MesRadar::mes).containsExactly("2027-01", "2027-02", "2027-03");
        RadarResponse.MesRadar janeiro = radar.meses().get(0);
        assertThat(janeiro.receitas()).isEqualByComparingTo("5200.00");
        assertThat(janeiro.despesas()).isEqualByComparingTo("350.00");   // 300 (previsto da luz) + 50 (sem orçamento)
        assertThat(janeiro.parcelas()).isEqualByComparingTo("1000.00");
        assertThat(janeiro.saldoFinal()).isEqualByComparingTo("4850.00");
        assertThat(radar.meses().get(1).saldoFinal()).isEqualByComparingTo("8550.00");
        assertThat(radar.saldoFinal()).isEqualByComparingTo("12250.00");
        assertThat(radar.semaforo()).isEqualTo("VERDE");
        assertThat(radar.deficitTrimestral()).isEqualByComparingTo("0");
        assertThat(radar.corteMensalSugerido()).isEqualByComparingTo("0");
        assertThat(radar.atrasados()).isEqualByComparingTo("10000.00");
    }

    @Test
    void pagarAParcelaDoMesNaoMudaAProjecao() {
        BigDecimal antes = radarService.radar(MEIO_DE_JANEIRO).saldoFinal();

        contratoService.pagarParcela(emprestimo.getId(), new PagamentoParcelaRequest(LocalDate.of(2027, 1, 14), banco.getId(),
                new BigDecimal("150.00"), new BigDecimal("850.00")));

        assertThat(radarService.radar(MEIO_DE_JANEIRO).saldoFinal()).isEqualByComparingTo(antes);
    }

    @Test
    void deficitDaVermelhoCorteSugeridoEReceitaIdeal() {
        orcar(saude, "6000.00");

        RadarResponse radar = radarService.radar(MEIO_DE_JANEIRO);

        assertThat(radar.saldoFinal()).isEqualByComparingTo("-5750.00");
        assertThat(radar.semaforo()).isEqualTo("VERMELHO");
        assertThat(radar.deficitTrimestral()).isEqualByComparingTo("5750.00");
        assertThat(radar.corteMensalSugerido()).isEqualByComparingTo("1916.67");
        assertThat(radar.receitaPrevistaMedia()).isEqualByComparingTo("5066.67");
        assertThat(radar.receitaIdeal()).isEqualByComparingTo("6983.34");
    }

    @Test
    void saldoPositivoMenorQueUmMesDeParcelasEAmarelo() {
        orcar(saude, "4000.00"); // saldo final 12.250 − 12.000 = 250 < 1.000 de parcelas

        RadarResponse radar = radarService.radar(MEIO_DE_JANEIRO);

        assertThat(radar.saldoFinal()).isEqualByComparingTo("250.00");
        assertThat(radar.colchao()).isEqualByComparingTo("1000.00");
        assertThat(radar.semaforo()).isEqualTo("AMARELO");
    }

    @Test
    void mesesDoAnoSemOrcamentoUsamSoAsParcelasEAvisam() {
        RadarResponse radar = radarService.radar(LocalDate.of(2027, 12, 10));

        assertThat(radar.meses()).extracting(RadarResponse.MesRadar::mes).containsExactly("2027-12", "2028-01", "2028-02");
        assertThat(radar.meses().get(1).receitas()).isEqualByComparingTo("0");
        assertThat(radar.avisos()).anyMatch(a -> a.contains("2028"));
    }

    @Test
    void radarNaApi() throws Exception {
        mvc.perform(get("/api/v1/painel/radar").param("data", "2027-01-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.semaforo").value("VERDE"))
                .andExpect(jsonPath("$.meses.length()").value(3));
    }

    private void orcar(Conta conta, String valor) {
        orcamentoService.criar(new ItemOrcamentoRequest(2027, conta.getId(), "Rubrica " + conta.getCodigo(), null, null, null,
                Collections.nCopies(12, new BigDecimal(valor)), "Dotação"));
    }

    private void lancar(LocalDate data, Conta debito, Conta credito, String valor) {
        lancamentoService.criar(new LancamentoRequest(data, "Teste", Titularidade.COMUM, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private ContratoPassivo contrato(String credor, Conta conta, String parcela, int parcelas, StatusContrato status) {
        return contratoService.criar(new ContratoRequest(credor, null, conta.getId(), Titularidade.RAFAEL, null,
                new BigDecimal("10000.00"), new BigDecimal(parcela), parcelas, new BigDecimal("1.50"), CARGA, status,
                CARGA, null, null, false));
    }

    private Conta conta(String codigo, String titulo, Regime regime) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.NAO_SE_APLICA, regime, null));
    }
}
