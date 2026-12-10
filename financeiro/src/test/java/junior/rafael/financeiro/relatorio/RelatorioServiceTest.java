package junior.rafael.financeiro.relatorio;

import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.importacao.ImportacaoService;
import junior.rafael.financeiro.importacao.PacoteCargaInicial;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.BalanceteResponse;
import junior.rafael.financeiro.response.BalanceteResponse.LinhaBalancete;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.RazaoResponse;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.RelatorioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class RelatorioServiceTest {

    static final LocalDate JAN_1 = LocalDate.of(2027, 1, 1);
    static final LocalDate JAN_31 = LocalDate.of(2027, 1, 31);
    static final LocalDate FEV_1 = LocalDate.of(2027, 2, 1);
    static final LocalDate FEV_28 = LocalDate.of(2027, 2, 28);

    @Autowired
    RelatorioService relatorioService;
    @Autowired
    ContaService contaService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ImportacaoService importacaoService;
    @Autowired
    ObjectMapper objectMapper;

    @Test
    void balanceteTemSaldoAnteriorMovimentoESaldoFinalComSinteticasSomandoFilhas() {
        Conta banco = conta("1.1.1.01", "Banco do Brasil");
        Conta caixa = conta("1.1.1.02", "Dinheiro");
        Conta salario = conta("4.1.1.01", "Salários");
        Conta energia = conta("3.1.2.01", "Energia");
        lancar(LocalDate.of(2027, 1, 5), Titularidade.RAFAEL, banco, salario, "1000.00");
        lancar(LocalDate.of(2027, 2, 5), Titularidade.RAFAEL, banco, salario, "1000.00");
        lancar(LocalDate.of(2027, 2, 6), Titularidade.COMUM, caixa, banco, "200.00");
        lancar(LocalDate.of(2027, 2, 10), Titularidade.COMUM, energia, banco, "350.00");

        BalanceteResponse fev = relatorioService.balancete(FEV_1, FEV_28, null);

        LinhaBalancete bb = linha(fev, "1.1.1.01");
        assertThat(bb.saldoAnterior()).isEqualByComparingTo("1000.00");
        assertThat(bb.debitos()).isEqualByComparingTo("1000.00");
        assertThat(bb.creditos()).isEqualByComparingTo("550.00");
        assertThat(bb.saldoFinal()).isEqualByComparingTo("1450.00");

        LinhaBalancete disponibilidades = linha(fev, "1.1.1");
        assertThat(disponibilidades.saldoFinal()).isEqualByComparingTo("1650.00");
        assertThat(disponibilidades.debitos()).isEqualByComparingTo("1200.00");

        assertThat(linha(fev, "4").saldoFinal()).isEqualByComparingTo("2000.00");
        assertThat(fev.totalDebitos()).isEqualByComparingTo(fev.totalCreditos());
        assertThat(fev.totalDebitos()).isEqualByComparingTo("1550.00");
        assertThat(fev.equilibrado()).isTrue();
    }

    @Test
    void razaoCalculaSaldoInicialDesdeOPrimeiroLancamentoEAcumulaNoPeriodo() {
        Conta banco = conta("1.1.1.01", "Banco do Brasil");
        Conta salario = conta("4.1.1.01", "Salários");
        Conta energia = conta("3.1.2.01", "Energia");
        lancar(LocalDate.of(2026, 3, 1), Titularidade.RAFAEL, banco, salario, "500.00");
        lancar(LocalDate.of(2027, 1, 5), Titularidade.RAFAEL, banco, salario, "1000.00");
        lancar(LocalDate.of(2027, 2, 5), Titularidade.RAFAEL, banco, salario, "1000.00");
        lancar(LocalDate.of(2027, 2, 10), Titularidade.COMUM, energia, banco, "350.00");

        RazaoResponse razao = relatorioService.razao("1.1.1.01", FEV_1, FEV_28, null);

        assertThat(razao.saldoInicial()).isEqualByComparingTo("1500.00");
        assertThat(razao.linhas()).hasSize(2);
        assertThat(razao.linhas().get(0).natureza()).isEqualTo(Natureza.D);
        assertThat(razao.linhas().get(0).contrapartida()).isEqualTo("4.1.1.01 Salários");
        assertThat(razao.linhas().get(0).saldo()).isEqualByComparingTo("2500.00");
        assertThat(razao.linhas().get(1).saldo()).isEqualByComparingTo("2150.00");
        assertThat(razao.saldoFinal()).isEqualByComparingTo("2150.00");
    }

    @Test
    void balancoPatrimonialLevaOResultadoDoExercicioParaOPatrimonioLiquido() throws Exception {
        importar();
        Conta banco = contaService.obterOuCriar("1.1.1.01", "Banco", ClassificacaoDfc.NAO_SE_APLICA);

        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(JAN_31, null);

        // Fixture: folha (+5.220 + 2.600 no banco, +362,90 na previdência) menos saúde 850 e pensões 858,20
        assertThat(bp.totalAtivo()).isEqualByComparingTo(new BigDecimal("392100.93").add(new BigDecimal("6474.70")));
        assertThat(bp.totalPassivo()).isEqualByComparingTo("334841.18");
        assertThat(bp.resultadoExercicio()).isEqualByComparingTo("6474.70");
        assertThat(bp.totalPatrimonioLiquido()).isEqualByComparingTo(new BigDecimal("57259.75").add(new BigDecimal("6474.70")));
        assertThat(bp.totalPassivoEPatrimonioLiquido()).isEqualByComparingTo(bp.totalAtivo());
        assertThat(bp.equilibrado()).isTrue();
        assertThat(banco.getId()).isNotNull();
    }

    @Test
    void cadaTitularFechaSozinhoEASomaDosTitularesEhOConsolidado() throws Exception {
        importar();

        BalancoPatrimonialResponse consolidado = relatorioService.balancoPatrimonial(JAN_31, null);
        BigDecimal somaAtivo = BigDecimal.ZERO;
        BigDecimal somaPassivoPl = BigDecimal.ZERO;
        for (Titularidade t : Titularidade.values()) {
            BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(JAN_31, t);
            assertThat(bp.equilibrado()).as("BP de %s fecha", t).isTrue();
            somaAtivo = somaAtivo.add(bp.totalAtivo());
            somaPassivoPl = somaPassivoPl.add(bp.totalPassivo()).add(bp.totalPatrimonioLiquido());

            BalanceteResponse balancete = relatorioService.balancete(JAN_1, JAN_31, t);
            assertThat(balancete.equilibrado()).as("Balancete de %s fecha", t).isTrue();
        }
        assertThat(somaAtivo).isEqualByComparingTo(consolidado.totalAtivo());
        assertThat(somaPassivoPl).isEqualByComparingTo(consolidado.totalPassivo().add(consolidado.totalPatrimonioLiquido()));

        BalancoPatrimonialResponse marisa = relatorioService.balancoPatrimonial(JAN_1, Titularidade.MARISA);
        assertThat(marisa.totalAtivo()).isEqualByComparingTo("14380.00");
        assertThat(marisa.totalPatrimonioLiquido()).isEqualByComparingTo("4947.76");
    }

    @Test
    void passivoSeparaCurtoELongoPrazoPelasParcelasDosProximos12Meses() throws Exception {
        importar();

        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(JAN_1, null);

        // Renegociação BB começa em mai/2027: só 8 parcelas no curto prazo; atrasados e cartão, 100% curto prazo
        assertThat(bp.totalPassivoCirculante()).isEqualByComparingTo("143955.72");
        assertThat(bp.totalPassivoNaoCirculante()).isEqualByComparingTo("190885.46");
        assertThat(bp.totalPassivo()).isEqualByComparingTo("334841.18");
        assertThat(valor(bp.passivoCirculante(), "2.1.1.01")).isEqualByComparingTo("59986.64");
        assertThat(valor(bp.passivoNaoCirculante(), "2.1.1.01")).isEqualByComparingTo("190885.46");
        assertThat(valor(bp.passivoCirculante(), "2.1.3.01")).isEqualByComparingTo("73335.12");
        assertThat(bp.equilibrado()).isTrue();
    }

    @Test
    void separacaoDoPassivoTambemFechaPorTitular() throws Exception {
        importar();

        BigDecimal circulante = BigDecimal.ZERO;
        BigDecimal naoCirculante = BigDecimal.ZERO;
        for (Titularidade t : Titularidade.values()) {
            BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(JAN_31, t);
            assertThat(bp.totalPassivoCirculante().add(bp.totalPassivoNaoCirculante())).as(t.name())
                    .isEqualByComparingTo(bp.totalPassivo());
            circulante = circulante.add(bp.totalPassivoCirculante());
            naoCirculante = naoCirculante.add(bp.totalPassivoNaoCirculante());
        }
        BalancoPatrimonialResponse consolidado = relatorioService.balancoPatrimonial(JAN_31, null);
        assertThat(circulante).isEqualByComparingTo(consolidado.totalPassivoCirculante());
        assertThat(naoCirculante).isEqualByComparingTo(consolidado.totalPassivoNaoCirculante());
        assertThat(relatorioService.balancoPatrimonial(JAN_1, Titularidade.MARISA).totalPassivoNaoCirculante()).isEqualByComparingTo("0");
    }

    private static BigDecimal valor(List<BalancoPatrimonialResponse.LinhaBalanco> linhas, String codigo) {
        return linhas.stream().filter(l -> l.codigo().equals(codigo))
                .map(BalancoPatrimonialResponse.LinhaBalanco::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void importar() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/carga/pacote-carga-inicial-2027.json")) {
            importacaoService.importar(objectMapper.readValue(in, PacoteCargaInicial.class), false);
        }
    }

    private Conta conta(String codigo, String titulo) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, null, null));
    }

    private void lancar(LocalDate data, Titularidade titularidade, Conta debito, Conta credito, String valor) {
        lancamentoService.criar(new LancamentoRequest(data, "teste", titularidade, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private static LinhaBalancete linha(BalanceteResponse balancete, String codigo) {
        return balancete.linhas().stream().filter(l -> l.codigo().equals(codigo)).findFirst().orElseThrow();
    }
}
