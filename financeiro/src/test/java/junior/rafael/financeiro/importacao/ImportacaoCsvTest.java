package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.service.ContaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** CSV UTF-8 com separador ";" (Manual, Seção 5.4, item 6): plano de contas, inventário de passivos e lançamentos. */
@IntegrationTest
class ImportacaoCsvTest {

    static final LocalDate ABERTURA = LocalDate.of(2027, 1, 1);

    static final String PLANO = """
            ﻿codigo;titulo;natureza;tipo;titularidade;classificacaoDfc;regime;saldoInicial;status
            1.1.1.01;Banco do Brasil — Conta Corrente;DEVEDORA;ANALITICA;COMUM;Caixa/Equiv.;CAIXA;1,00;ATIVA
            1.2.2.01;Previdência Privada (Saldo Acumulado);DEVEDORA;ANALITICA;RAFAEL;Investimento;COMPETENCIA;377.720,93;ATIVA
            2.1.1.01;Empréstimos e Consignados Vigentes Curto Prazo;CREDORA;ANALITICA;RAFAEL;Financiamento;COMPETENCIA;7.513,19;ATIVA
            3.2.1.01;"Pensões Fixas; Obrigatórias";DEVEDORA;ANALITICA;RAFAEL;Operacional;COMPETENCIA;;ATIVA
            4.1.1.01;Salários ou Rendas;CREDORA;ANALITICA;RAFAEL;Operacional;COMPETENCIA;;ATIVA
            5.1.1.01;Previsão Inicial da Receita;CREDORA;ANALITICA;COMUM;Não se aplica;ORCAMENTARIO;;ATIVA
            """;

    static final String INVENTARIO = """
            id;credor;contrato;titularidade;saldoDevedor;valorParcela;parcelasAVencer;taxaJurosMensal;inicioCarencia;status
            DIV-01;Crédito Salário BB;SAL-2026-01;RAFAEL;7.513,19;398,40;24;6,81;2027-01;ATIVO
            """;

    static final String LANCAMENTOS = """
            idExterno;dataCompetencia;dataCaixa;titularidade;contaDebito;contaCredito;valor;historico
            LAN-2027-0001;05/01/2027;05/01/2027;RAFAEL;1.1.1.01 - Banco do Brasil — Conta Corrente;4.1.1.01 - Salários ou Rendas;5.220,00;Folha Rafael Jan/2027
            """;

    @Autowired
    ImportacaoService importacaoService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContaRepository contaRepository;
    @Autowired
    ContratoPassivoRepository contratoRepository;
    @Autowired
    LancamentoRepository lancamentoRepository;

    @Test
    void planoDeContasCriaContasSinteticasEAberturaDoAtivo() {
        ImportacaoResultado resultado = importacaoService.importarCsv(TipoCsv.PLANO_CONTAS, PLANO, false);

        assertThat(contaRepository.findByCodigo("3.2.1.01").orElseThrow().getTitulo()).isEqualTo("Pensões Fixas; Obrigatórias");
        assertThat(contaRepository.findByCodigo("5.1.1.01")).isEmpty();
        assertThat(contaRepository.findByCodigo("1.2")).isPresent();
        assertThat(resultado.contasCriadas()).isGreaterThanOrEqualTo(5);
        assertThat(contaService.saldo("1.2.2.01", ABERTURA)).isEqualByComparingTo("377720.93");
        assertThat(contaService.saldo("1.1.1.01", ABERTURA)).isEqualByComparingTo("1.00");
    }

    @Test
    void inventarioAceitaInicioDaCarenciaNoFormatoBrasileiroERecusaDataIlegivel() {
        importacaoService.importarCsv(TipoCsv.PLANO_CONTAS, PLANO, false);

        importacaoService.importarCsv(TipoCsv.INVENTARIO_PASSIVOS, INVENTARIO.replace(";2027-01;", ";01/05/2027;"), false);
        assertThat(contratoRepository.findByIdExterno("DIV-01").orElseThrow().getInicioCarencia())
                .isEqualTo(LocalDate.of(2027, 5, 1));

        String mesAno = INVENTARIO.replace("DIV-01", "DIV-02").replace(";2027-01;", ";06/2027;");
        importacaoService.importarCsv(TipoCsv.INVENTARIO_PASSIVOS, mesAno, false);
        assertThat(contratoRepository.findByIdExterno("DIV-02").orElseThrow().getInicioCarencia())
                .isEqualTo(LocalDate.of(2027, 6, 1));

        String ilegivel = INVENTARIO.replace("DIV-01", "DIV-03").replace(";2027-01;", ";maio;");
        assertThatThrownBy(() -> importacaoService.importarCsv(TipoCsv.INVENTARIO_PASSIVOS, ilegivel, false))
                .isInstanceOf(RegraContabilException.class)
                .hasMessageContaining("inicioCarencia");
    }

    @Test
    void inventarioDePassivosCriaContratosQueEntramNaAbertura() {
        importacaoService.importarCsv(TipoCsv.PLANO_CONTAS, PLANO, false);

        importacaoService.importarCsv(TipoCsv.INVENTARIO_PASSIVOS, INVENTARIO, false);

        ContratoPassivo contrato = contratoRepository.findByIdExterno("DIV-01").orElseThrow();
        assertThat(contrato.getTaxaMensal()).isEqualByComparingTo("6.81");
        assertThat(contrato.getParcelasAVencer()).isEqualTo(24);
        assertThat(contaService.saldo("2.1.1.01", ABERTURA)).isEqualByComparingTo("7513.19");
        assertThat(contaService.saldo("2", ABERTURA)).isEqualByComparingTo(contaService.saldo("1", ABERTURA));
    }

    @Test
    void lancamentosAceitamDataEValorNoFormatoBrasileiroESaoIdempotentes() {
        importacaoService.importarCsv(TipoCsv.PLANO_CONTAS, PLANO, false);

        importacaoService.importarCsv(TipoCsv.LANCAMENTOS, LANCAMENTOS, false);
        ImportacaoResultado segunda = importacaoService.importarCsv(TipoCsv.LANCAMENTOS, LANCAMENTOS, false);

        Lancamento folha = lancamentoRepository.findByIdExterno("LAN-2027-0001").orElseThrow();
        assertThat(folha.getData()).isEqualTo(LocalDate.of(2027, 1, 5));
        assertThat(folha.getTitularidade()).isEqualTo(Titularidade.RAFAEL);
        assertThat(folha.totalDebitos()).isEqualByComparingTo("5220.00");
        assertThat(segunda.lancamentosIgnorados()).isEqualTo(1);
    }

    static final String PLANO_REALIZADO = """
            codigo;titulo;titularidade
            1.1.1.01;Banco do Brasil — Conta Corrente;COMUM
            1.1.2.01;Cartão Vale Alimentação;COMUM
            3.2.2.01;Supermercado e Alimentação — VA;COMUM
            3.6.1.02;Despesas Pessoais — Marisa;MARISA
            4.1.1.02;Salários ou Rendas;MARISA
            """;

    static final String REALIZADO = """
            ID_Lancamento;Data;Mes_Ref;Semana;Tipo;Categoria;Descricao;Valor;Dentro_do_Plano;Observacoes
            R-0001;05/01/2027;jan/27;1;Entrada;Salário / Renda Marisa;Salário Marisa;2.600,00;Sim;
            R-0002;08/01/2027;jan/27;2;Saída;Supermercado (VA);Compra do mês;-350,00;Sim;Angeloni
            R-0003;09/01/2027;jan/27;2;Saída;Despesas Pessoais - Marisa;Podologia;120,00;Sim;
            """;

    @Test
    void realizadoViraPartidasDobradasPeloDeParaDeCategorias() {
        importacaoService.importarCsv(TipoCsv.PLANO_CONTAS, PLANO_REALIZADO, false);

        ImportacaoResultado resultado = importacaoService.importarCsv(TipoCsv.REALIZADO, REALIZADO, false);

        assertThat(resultado.lancamentosCriados()).isEqualTo(3);
        Lancamento salario = lancamentoRepository.findByIdExterno("R-0001").orElseThrow();
        assertThat(salario.getTitularidade()).isEqualTo(Titularidade.MARISA);
        assertThat(partidas(salario)).containsExactlyInAnyOrder("1.1.1.01:D:2600.00", "4.1.1.02:C:2600.00");
        Lancamento mercado = lancamentoRepository.findByIdExterno("R-0002").orElseThrow();
        assertThat(mercado.getTitularidade()).isEqualTo(Titularidade.COMUM);
        assertThat(partidas(mercado)).containsExactlyInAnyOrder("3.2.2.01:D:350.00", "1.1.2.01:C:350.00");
        assertThat(mercado.getHistorico()).isEqualTo("Compra do mês — Angeloni");
        assertThat(partidas(lancamentoRepository.findByIdExterno("R-0003").orElseThrow()))
                .containsExactlyInAnyOrder("3.6.1.02:D:120.00", "1.1.1.01:C:120.00");
        assertThat(importacaoService.importarCsv(TipoCsv.REALIZADO, REALIZADO, false).lancamentosIgnorados()).isEqualTo(3);
    }

    @Test
    void realizadoComCategoriaForaDoDeParaApontaALinha() {
        String desconhecida = REALIZADO.replace("Despesas Pessoais - Marisa", "Viagem");

        assertThatThrownBy(() -> importacaoService.importarCsv(TipoCsv.REALIZADO, desconhecida, false))
                .isInstanceOf(RegraContabilException.class)
                .hasMessageContaining("linha 4").hasMessageContaining("Viagem");
    }

    @Test
    void realizadoComTipoContrarioAoDaCategoriaEhRecusado() {
        String invertido = REALIZADO.replace("R-0001;05/01/2027;jan/27;1;Entrada", "R-0001;05/01/2027;jan/27;1;Saída");

        assertThatThrownBy(() -> importacaoService.importarCsv(TipoCsv.REALIZADO, invertido, false))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CSV_INVALIDO");
    }

    @Test
    void simularNaoGrava() {
        ImportacaoResultado previa = importacaoService.importarCsv(TipoCsv.PLANO_CONTAS, PLANO, true);

        assertThat(previa.simulacao()).isTrue();
        assertThat(contaRepository.count()).isZero();
    }

    @Test
    void colunaObrigatoriaAusenteRetornaErroDeValidacao() {
        String semValor = "idExterno;dataCompetencia;titularidade;contaDebito;contaCredito;historico\nX;05/01/2027;RAFAEL;1.1.1.01;4.1.1.01;teste\n";

        assertThatThrownBy(() -> importacaoService.importarCsv(TipoCsv.LANCAMENTOS, semValor, false))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CSV_INVALIDO");
    }

    private static java.util.List<String> partidas(Lancamento l) {
        return l.getPartidas().stream()
                .map(p -> p.getConta().getCodigo() + ":" + p.getNatureza() + ":" + p.getValor().setScale(2))
                .toList();
    }

    @Test
    void valorIlegivelApontaALinha() {
        String ruim = LANCAMENTOS.replace("5.220,00", "cinco mil");

        assertThatThrownBy(() -> importacaoService.importarCsv(TipoCsv.LANCAMENTOS, ruim, false))
                .isInstanceOf(RegraContabilException.class)
                .hasMessageContaining("linha 2");
    }
}
