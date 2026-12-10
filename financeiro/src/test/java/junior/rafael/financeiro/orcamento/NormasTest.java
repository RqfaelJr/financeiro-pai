package junior.rafael.financeiro.orcamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.TetoVariavelResponse;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.OrcamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class NormasTest {

    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContratoService contratoService;

    Conta banco;
    Conta combustivel;
    Conta lazer;
    Conta transporte;
    Conta cartao;
    Conta emprestimos;

    @BeforeEach
    void plano() {
        banco = conta("1.1.1.01", "Banco do Brasil", false);
        combustivel = conta("3.2.1.01", "Combustível", false);
        transporte = conta("3.2.1.02", "Transporte variável", true);
        lazer = conta("3.4.1.03", "Lazer & Diversos", true);
        cartao = conta("2.1.2.02", "Cartão Nubank", false);
        emprestimos = conta("2.1.1.01", "Empréstimos", false);
        teto(lazer, "1200.00");
        teto(transporte, "400.00");
    }

    @Test
    void tetoDoMesESomaDasRubricasVariaveisEConsumoSoDasContasVariaveis() {
        gastar(LocalDate.of(2027, 2, 3), lazer, "500.00");
        gastar(LocalDate.of(2027, 2, 10), transporte, "300.00");
        gastar(LocalDate.of(2027, 2, 10), combustivel, "800.00"); // despesa fixa: não consome o teto
        gastar(LocalDate.of(2027, 3, 1), lazer, "999.00");          // outro mês

        TetoVariavelResponse.Periodo mes = orcamentoService.tetoVariavel(LocalDate.of(2027, 2, 15)).mes();

        assertThat(mes.inicio()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(mes.fim()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(mes.teto()).isEqualByComparingTo("1600.00");
        assertThat(mes.consumido()).isEqualByComparingTo("800.00");
        assertThat(mes.disponivel()).isEqualByComparingTo("800.00");
        assertThat(mes.percentual()).isEqualByComparingTo("50.0");
        assertThat(mes.nivel()).isEqualTo("VERDE");
    }

    @Test
    void amareloEm80PorCentoEVermelhoEm100() {
        gastar(LocalDate.of(2027, 2, 3), lazer, "1280.00");
        assertThat(orcamentoService.tetoVariavel(LocalDate.of(2027, 2, 3)).mes().nivel()).isEqualTo("AMARELO");

        gastar(LocalDate.of(2027, 2, 4), lazer, "320.00");
        TetoVariavelResponse.Periodo mes = orcamentoService.tetoVariavel(LocalDate.of(2027, 2, 4)).mes();
        assertThat(mes.nivel()).isEqualTo("VERMELHO");
        assertThat(mes.disponivel()).isEqualByComparingTo("0");
    }

    @Test
    void semanaEUmQuartoDoTetoEmBlocosDeSeteDiasComOFimDoMesNaUltima() {
        gastar(LocalDate.of(2027, 2, 2), lazer, "100.00");   // semana 1 (01–07)
        gastar(LocalDate.of(2027, 2, 23), lazer, "250.00");  // semana 4 (22–28)
        gastar(LocalDate.of(2027, 2, 28), lazer, "100.00");

        TetoVariavelResponse.Periodo semana = orcamentoService.tetoVariavel(LocalDate.of(2027, 2, 25)).semana();

        assertThat(semana.inicio()).isEqualTo(LocalDate.of(2027, 2, 22));
        assertThat(semana.fim()).isEqualTo(LocalDate.of(2027, 2, 28));
        assertThat(semana.teto()).isEqualByComparingTo("400.00");
        assertThat(semana.consumido()).isEqualByComparingTo("350.00");
        assertThat(semana.nivel()).isEqualTo("AMARELO");

        TetoVariavelResponse.Periodo maio = orcamentoService.tetoVariavel(LocalDate.of(2027, 5, 30)).semana();
        assertThat(maio.inicio()).isEqualTo(LocalDate.of(2027, 5, 22));
        assertThat(maio.fim()).isEqualTo(LocalDate.of(2027, 5, 31));
    }

    @Test
    void estornoDevolveAoTeto() {
        Lancamento gasto = gastar(LocalDate.of(2027, 2, 3), lazer, "500.00");
        lancamentoService.estornar(gasto.getId(), new EstornoRequest(LocalDate.of(2027, 2, 5), "Compra cancelada"));

        assertThat(orcamentoService.tetoVariavel(LocalDate.of(2027, 2, 5)).mes().consumido()).isEqualByComparingTo("0");
    }

    @Test
    void semTetoNoOrcamentoNaoHaPercentual() {
        TetoVariavelResponse.Periodo mes = orcamentoService.tetoVariavel(LocalDate.of(2028, 1, 10)).mes();

        assertThat(mes.teto()).isEqualByComparingTo("0");
        assertThat(mes.nivel()).isEqualTo("SEM_TETO");
        assertThat(mes.percentual()).isNull();
    }

    @Test
    void norma1CompraParceladaNoCartaoQueCabeNaMargemDoTetoDispensaJustificativa() {
        gastar(LocalDate.of(2027, 2, 3), lazer, "1000.00"); // margem do mês: 600,00

        assertThat(contratoService.criar(compraNoCartao("600.00", null)).getId()).isNotNull();
    }

    @Test
    void norma1ParcelaAcimaDaMargemExigeJustificativa() {
        gastar(LocalDate.of(2027, 2, 3), lazer, "1000.00");

        assertThatThrownBy(() -> contratoService.criar(compraNoCartao("600.01", null)))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "NORMA_1_SEM_ORCAMENTO")
                .hasMessageContaining("600,00");
        assertThat(contratoService.criar(compraNoCartao("600.01", "Geladeira quebrou")).getJustificativaNorma1())
                .isEqualTo("Geladeira quebrou");
    }

    @Test
    void norma1EmprestimoNovoSempreExigeJustificativa() {
        assertThatThrownBy(() -> contratoService.criar(new ContratoRequest("Empréstimo pessoal", null, emprestimos.getId(),
                Titularidade.RAFAEL, null, new BigDecimal("1000.00"), new BigDecimal("10.00"), 10, new BigDecimal("2.00"),
                null, StatusContrato.ATIVO, LocalDate.of(2027, 2, 10), null, banco.getId(), false)))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "NORMA_1_SEM_ORCAMENTO");
    }

    private ContratoRequest compraNoCartao(String parcela, String justificativa) {
        return new ContratoRequest("Compra parcelada", null, cartao.getId(), Titularidade.COMUM, null,
                new BigDecimal(parcela).multiply(BigDecimal.valueOf(3)), new BigDecimal(parcela), 3, BigDecimal.ZERO, null,
                StatusContrato.ATIVO, LocalDate.of(2027, 2, 10), justificativa, combustivel.getId(), false);
    }

    private Lancamento gastar(LocalDate data, Conta despesa, String valor) {
        return lancamentoService.criar(new LancamentoRequest(data, "Gasto", Titularidade.COMUM, null, null, List.of(
                new PartidaRequest(despesa.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(banco.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private void teto(Conta conta, String valor) {
        orcamentoService.criar(new ItemOrcamentoRequest(2027, conta.getId(), "Teto " + conta.getTitulo(), null, null, null,
                Collections.nCopies(12, new BigDecimal(valor)), "Teto da Norma 3"));
    }

    private Conta conta(String codigo, String titulo, boolean variavel) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, null, null, variavel));
    }
}
