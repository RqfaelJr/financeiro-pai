package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.ImportacaoCimResultado.Conferencia;
import junior.rafael.financeiro.importacao.ImportacaoCimResultado.MesCim;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.repository.RegistroCimRepository;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.FechamentoService;
import junior.rafael.financeiro.service.LancamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CIM do FCCP (MGS v1.9, 4.4.1): só o PIX entra no SCF; conferências (a), (b), (c) e nenhum registro apagado. */
@IntegrationTest
class ImportacaoCimTest {

    static final String CABECALHO = "mes_referencia;modo_calculo;saldo_inicial;receita_salario_liquido;receita_extras;"
            + "resgate_reserva;total_receitas;total_despesas_pessoais;cota_mensal;repasse_previsto;"
            + "pix_efetivamente_transferido;ajuste_conciliacao;saldo_final;status_mes;data_fechamento;"
            + "justificativa_reabertura\n";
    // Valores fictícios
    static final String JAN = "2027-01;COTA_FIXA;100.00;3000.00;0.00;0.00;3000.00;380.00;400.00;2200.00;2200.00;0.00;"
            + "120.00;FECHADO;2027-01-31;\n";
    static final String FEV = "2027-02;COTA_FIXA;120.00;3000.00;0.00;0.00;3000.00;400.00;400.00;2200.00;2200.00;0.00;"
            + "120.00;FECHADO;2027-02-28;\n";

    @Autowired
    ImportacaoCimService cimService;
    @Autowired
    ContaService contaService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    LancamentoRepository lancamentoRepository;
    @Autowired
    RegistroCimRepository registroRepository;
    @Autowired
    FechamentoService fechamentoService;

    Conta banco;
    Conta salarioMarisa;

    @BeforeEach
    void plano() {
        banco = contaService.criar(new ContaRequest("1.1.1.01", "Banco do Brasil", ClassificacaoDfc.NAO_SE_APLICA, null, null));
        salarioMarisa = contaService.criar(new ContaRequest("4.1.1.02", "Salários ou Rendas — Marisa",
                ClassificacaoDfc.OPERACIONAL, null, Titularidade.MARISA));
    }

    @Test
    void lancaSoOPixEConfereOsTresPontos() {
        ImportacaoCimResultado r = cimService.importar(CABECALHO + JAN + FEV, false);

        assertThat(r.meses()).extracting(MesCim::situacao).containsExactly("NOVO", "NOVO");
        assertThat(r.meses()).extracting(MesCim::lancamento).containsExactly("CRIADO", "CRIADO");
        assertThat(r.meses()).allSatisfy(m -> assertThat(m.conferencias()).allMatch(Conferencia::ok));
        assertThat(lancamentoRepository.existsByIdExterno("CIM-2027-01")).isTrue();
        // Só o PIX: banco +2.200 por mês; saldos e repasse previsto não viram lançamento
        assertThat(contaService.saldo("1.1.1.01", LocalDate.of(2027, 2, 28))).isEqualByComparingTo("4400.00");
        assertThat(contaService.saldo("4.1.1.02", LocalDate.of(2027, 2, 28))).isEqualByComparingTo("4400.00");
        assertThat(fechamentoService.preValidacao(YearMonth.of(2027, 1)).alertas())
                .filteredOn(a -> a.codigo().equals("CIM")).singleElement().satisfies(a -> assertThat(a.ok()).isTrue());
    }

    @Test
    void repasseDivergenteEQuebraDeContinuidadeSaoSinalizados() {
        String fevQuebrado = "2027-02;COTA_FIXA;150.00;3000.00;0.00;0.00;3000.00;400.00;400.00;2400.00;2200.00;0.00;"
                + "120.00;FECHADO;2027-02-28;\n";

        MesCim fev = cimService.importar(CABECALHO + JAN + fevQuebrado, false).meses().get(1);

        assertThat(conferencia(fev, "REPASSE_X_PIX").ok()).isFalse();
        assertThat(conferencia(fev, "REPASSE_X_PIX").mensagem()).contains("2400.00").contains("2200.00");
        assertThat(conferencia(fev, "CONTINUIDADE").ok()).isFalse();
        assertThat(conferencia(fev, "CONTINUIDADE").mensagem()).contains("150.00").contains("120.00");
    }

    @Test
    void reenvioNaoDuplicaERetificacaoViraVersaoNovaSemApagar() {
        cimService.importar(CABECALHO + JAN, false);

        MesCim igual = cimService.importar(CABECALHO + JAN, false).meses().get(0);
        assertThat(igual.situacao()).isEqualTo("SEM_ALTERACAO");
        assertThat(igual.lancamento()).isEqualTo("JA_LANCADO");

        String janRetificado = JAN.replace(";2200.00;2200.00;", ";2200.00;2000.00;");
        MesCim retificado = cimService.importar(CABECALHO + janRetificado, false).meses().get(0);
        assertThat(retificado.situacao()).isEqualTo("RETIFICADO");
        assertThat(retificado.versao()).isEqualTo(2);
        // O lançamento já feito não muda sozinho: a conferência (a) aponta a diferença para estorno/ajuste
        assertThat(retificado.lancamento()).isEqualTo("JA_LANCADO");
        assertThat(conferencia(retificado, "PIX_X_BANCO").ok()).isFalse();
        assertThat(registroRepository.count()).isEqualTo(2);
        assertThat(cimService.situacao(2027).log()).extracting(SituacaoCim.Log::codigo)
                .contains("VERSAO_NOVA", "SEM_ALTERACAO", "RETIFICACAO", "LANCAMENTO_PIX");
    }

    @Test
    void pixJaLancadoPeloExtratoNaoDuplicaEDiferencaAparece() {
        lancamentoService.criar(new LancamentoRequest(LocalDate.of(2027, 1, 30), "PIX Marisa (extrato)", Titularidade.MARISA,
                null, null, List.of(new PartidaRequest(banco.getId(), Natureza.D, new BigDecimal("2100.00")),
                new PartidaRequest(salarioMarisa.getId(), Natureza.C, new BigDecimal("2100.00")))));

        MesCim jan = cimService.importar(CABECALHO + JAN, false).meses().get(0);

        assertThat(jan.lancamento()).isEqualTo("JA_LANCADO");
        assertThat(jan.pixNoBanco()).isEqualByComparingTo("2100.00");
        assertThat(conferencia(jan, "PIX_X_BANCO").ok()).isFalse();
        assertThat(fechamentoService.preValidacao(YearMonth.of(2027, 1)).alertas())
                .filteredOn(a -> a.codigo().equals("CIM")).singleElement()
                .satisfies(a -> assertThat(a.detalhe()).contains("2200.00").contains("2100.00"));
    }

    @Test
    void simulacaoNaoGravaEMesSemCimAlertaNoFechamento() {
        // A prévia roda em transação própria (não enxerga o plano deste teste): mês sem PIX não precisa das contas
        ImportacaoCimResultado previa = cimService.importar(CABECALHO + JAN.replace(";2200.00;2200.00;", ";2200.00;0.00;"), true);

        assertThat(previa.simulacao()).isTrue();
        assertThat(previa.meses().get(0).situacao()).isEqualTo("NOVO");
        assertThat(previa.meses().get(0).lancamento()).isEqualTo("SEM_PIX");
        assertThat(registroRepository.count()).isZero();
        assertThat(lancamentoRepository.existsByIdExterno("CIM-2027-01")).isFalse();
        assertThat(fechamentoService.preValidacao(YearMonth.of(2027, 1)).alertas())
                .filteredOn(a -> a.codigo().equals("CIM")).singleElement()
                .satisfies(a -> assertThat(a.detalhe()).contains("não importado"));
    }

    @Test
    void formatoForaDoOficialERecusado() {
        assertCimInvalido("﻿" + CABECALHO + JAN, "BOM");
        assertCimInvalido(CABECALHO + JAN.replace("2200.00;2200.00", "2200,00;2200,00"), "ponto decimal");
        assertCimInvalido(CABECALHO.replace("cota_mensal", "cota") + JAN, "cabeçalho");
        assertCimInvalido(CABECALHO + "2027-01;COTA_FIXA;100.00\n", "colunas");
    }

    private void assertCimInvalido(String csv, String trecho) {
        assertThatThrownBy(() -> cimService.importar(csv, false)).isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "CIM_INVALIDO").hasMessageContaining(trecho);
    }

    private static Conferencia conferencia(MesCim mes, String codigo) {
        return mes.conferencias().stream().filter(c -> c.codigo().equals(codigo)).findFirst().orElseThrow();
    }
}
