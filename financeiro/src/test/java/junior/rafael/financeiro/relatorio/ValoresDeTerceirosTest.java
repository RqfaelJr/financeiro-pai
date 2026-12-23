package junior.rafael.financeiro.relatorio;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.BfResponse;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.BalancoFinanceiroService;
import junior.rafael.financeiro.service.BalancoOrcamentarioService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.PrevistoRealizadoService;
import junior.rafael.financeiro.service.RelatorioService;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Recursos de terceiros sob custódia (PCF v1.3): 1.1.5.01 espelhado em 2.1.4.01. O passivo entra no BP com saldo
 * inicial próprio (sem contrato) e fica fora do orçamento; no BF o dinheiro de terceiros é extraorçamentário.
 */
@IntegrationTest
class ValoresDeTerceirosTest {

    @Autowired
    ContaService contaService;
    @Autowired
    AberturaService aberturaService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    RelatorioService relatorioService;
    @Autowired
    BalancoOrcamentarioService boService;
    @Autowired
    BalancoFinanceiroService bfService;
    @Autowired
    PrevistoRealizadoService previstoRealizadoService;

    Conta banco;
    Conta aplicacaoTerceiros;
    Conta depositosTerceiros;

    @BeforeEach
    void plano() {
        banco = conta("1.1.1.01", "Banco do Brasil");
        aplicacaoTerceiros = conta("1.1.5.01", "Aplicações Financeiras — Recursos de Terceiros");
        depositosTerceiros = conta("2.1.4.01", "Depósitos e Valores de Terceiros a Restituir");
    }

    @Test
    void saldoInicialDeTerceirosEntraNoPassivoSemContrato() {
        aberturaService.definirSaldoInicial(aplicacaoTerceiros.getId(), Titularidade.COMUM, new BigDecimal("1000.00"));
        aberturaService.definirSaldoInicial(depositosTerceiros.getId(), Titularidade.COMUM, new BigDecimal("1000.00"));

        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(LocalDate.of(2027, 1, 1), null);

        assertThat(bp.equilibrado()).isTrue();
        assertThat(bp.totalPassivo()).isEqualByComparingTo("1000.00");
        assertThat(bp.passivoCirculante()).extracting(BalancoPatrimonialResponse.LinhaBalanco::codigo)
                .containsExactly("2.1.4.01");
        assertThat(bp.totalPatrimonioLiquido()).isEqualByComparingTo("0");
    }

    @Test
    void dinheiroDeTerceirosNoBancoEExtraorcamentarioEFicaForaDoOrcamento() {
        lancar(LocalDate.of(2027, 1, 10), banco, depositosTerceiros, "500.00"); // recebe para repassar
        lancar(LocalDate.of(2027, 1, 20), depositosTerceiros, banco, "200.00"); // restitui parte

        BfResponse bf = bfService.bf(Periodicidade.MES, 2027, 1, null);
        assertThat(linha(bf.ingressos(), "3").atual()).isEqualByComparingTo("500.00");
        assertThat(linha(bf.ingressos(), "1.2.1").atual()).isEqualByComparingTo("0");
        assertThat(linha(bf.dispendios(), "7").atual()).isEqualByComparingTo("200.00");
        assertThat(linha(bf.dispendios(), "5.2.2").atual()).isEqualByComparingTo("0");
        assertThat(bf.equilibrado()).isTrue();

        BoResponse bo = boService.bo(Periodicidade.MES, 2027, 1, null);
        assertThat(bo.receitas()).filteredOn(l -> l.referencia().equals("2.1"))
                .singleElement().satisfies(l -> assertThat(l.realizada()).isEqualByComparingTo("0"));
        assertThat(bo.despesas()).filteredOn(l -> l.referencia().equals("4.2"))
                .singleElement().satisfies(l -> assertThat(l.paga()).isEqualByComparingTo("0"));

        assertThat(previstoRealizadoService.porContaEMes(2027, null))
                .noneMatch(l -> l.codigoConta().equals("2.1.4.01"));
    }

    private static BfResponse.LinhaBf linha(List<BfResponse.LinhaBf> linhas, String ref) {
        return linhas.stream().filter(l -> l.referencia().equals(ref)).findFirst().orElseThrow();
    }

    private void lancar(LocalDate data, Conta debito, Conta credito, String valor) {
        lancamentoService.criar(new LancamentoRequest(data, "Terceiros", Titularidade.COMUM, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private Conta conta(String codigo, String titulo) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.NAO_SE_APLICA, null, Titularidade.COMUM));
    }
}
