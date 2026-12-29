package junior.rafael.financeiro.importacao;

import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.conta.TitulosSinteticas;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.ContaImportada;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.ContratoImportado;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.LancamentoImportado;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class ImportacaoServiceTest {

    static final LocalDate ABERTURA = LocalDate.of(2027, 1, 1);

    @Autowired
    ImportacaoService importacaoService;
    @Autowired
    AberturaService aberturaService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    ContaRepository contaRepository;
    @Autowired
    ContratoPassivoRepository contratoRepository;
    @Autowired
    LancamentoRepository lancamentoRepository;
    @Autowired
    ObjectMapper objectMapper;

    @Test
    void importaPlanoSinteticasAberturaContratosELancamentos() throws IOException {
        ImportacaoResultado resultado = importacaoService.importar(pacote(), false);

        assertThat(resultado.contasCriadas()).isEqualTo(32);
        assertThat(resultado.contratosCriados()).isEqualTo(8);
        assertThat(resultado.lancamentosCriados()).isEqualTo(6);
        assertThat(resultado.aberturas()).extracting("titularidade")
                .containsExactlyInAnyOrder(Titularidade.RAFAEL, Titularidade.MARISA, Titularidade.COMUM);

        assertThat(contaRepository.findByCodigo("1.2.2")).isPresent();
        assertThat(contaRepository.findByCodigo("2")).isPresent();
        assertThat(contratoRepository.findAll()).extracting(ContratoPassivo::getCredor)
                .contains("Cooperforte (Atraso Recente — Risco Judicial)");

        Lancamento folha = lancamentoRepository.findAll().stream()
                .filter(l -> "LAN-2027-0001".equals(l.getIdExterno())).findFirst().orElseThrow();
        assertThat(folha.getPartidas()).extracting(p -> p.getConta().getCodigo() + ":" + p.getNatureza())
                .containsExactlyInAnyOrder("1.1.1.01:D", "4.1.1.01:C");
    }

    @Test
    void balancoDeAberturaFechaComOsValoresDoManual() throws IOException {
        importacaoService.importar(pacote(), false);

        assertThat(contaService.saldo("1.2.2.01", ABERTURA)).isEqualByComparingTo("377720.93");
        assertThat(contaService.saldo("1.2.1.01", ABERTURA)).isEqualByComparingTo("14380.00");
        assertThat(contaService.saldo("1", ABERTURA)).isEqualByComparingTo("392100.93");
        assertThat(contaService.saldo("2.1", ABERTURA).add(contaService.saldo("2.2", ABERTURA))).isEqualByComparingTo("334841.18");
        assertThat(contaService.saldo("2.3.1.01", ABERTURA)).isEqualByComparingTo("57259.75");
        assertThat(contaService.saldo("2", ABERTURA)).isEqualByComparingTo(contaService.saldo("1", ABERTURA));
    }

    @Test
    void cadaTitularTemSuaAberturaEquilibradaComPLPelaDiferenca() throws IOException {
        importacaoService.importar(pacote(), false);

        Lancamento marisa = aberturaService.abertura(Titularidade.MARISA).orElseThrow();
        assertThat(marisa.totalDebitos()).isEqualByComparingTo(marisa.totalCreditos());
        assertThat(valor(marisa, "1.2.1.01", Natureza.D)).isEqualByComparingTo("14380.00");
        assertThat(valor(marisa, "2.1.1.02", Natureza.C)).isEqualByComparingTo("9432.24");
        assertThat(valor(marisa, "2.3.1.01", Natureza.C)).isEqualByComparingTo("4947.76");

        Lancamento comum = aberturaService.abertura(Titularidade.COMUM).orElseThrow();
        assertThat(valor(comum, "2.1.2.03", Natureza.C)).isEqualByComparingTo("1201.72");
        assertThat(valor(comum, "2.3.1.01", Natureza.D)).isEqualByComparingTo("1201.72");
    }

    @Test
    void importarDuasVezesNaoDuplicaNada() throws IOException {
        importacaoService.importar(pacote(), false);
        long contas = contaRepository.count();
        long contratos = contratoRepository.count();
        long lancamentos = lancamentoRepository.count();

        ImportacaoResultado segunda = importacaoService.importar(pacote(), false);

        assertThat(segunda.contasCriadas()).isZero();
        assertThat(segunda.lancamentosIgnorados()).isEqualTo(6);
        assertThat(contaRepository.count()).isEqualTo(contas);
        assertThat(contratoRepository.count()).isEqualTo(contratos);
        assertThat(lancamentoRepository.count()).isEqualTo(lancamentos);
        assertThat(contaService.saldo("1", ABERTURA)).isEqualByComparingTo("392100.93");
    }

    @Test
    void contratosQueNaoBatemComOPassivoExigivelBloqueiamACargaInteira() throws IOException {
        PacoteCargaInicial original = pacote();
        List<ContratoImportado> contratos = new ArrayList<>(original.inventarioPassivos());
        ContratoImportado primeiro = contratos.get(0);
        contratos.set(0, primeiro.comSaldo(primeiro.saldoDevedor().add(BigDecimal.ONE)));
        PacoteCargaInicial divergente = original.comContratos(contratos);

        assertThatThrownBy(() -> importacaoService.importar(divergente, false))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTRATOS_DIVERGENTES_DO_PASSIVO");

        assertThat(contaRepository.count()).isZero();
        assertThat(lancamentoRepository.count()).isZero();
    }

    @Test
    void contaSugeridaParaCadaContratoPodeSerSobrescrita() throws IOException {
        ImportacaoResultado previa = importacaoService.importar(pacote(), true);

        assertThat(previa.contratos()).filteredOn(c -> c.credor().startsWith("Cooperforte"))
                .extracting("codigoConta").containsExactly("2.1.3.01");
        assertThat(previa.contratos()).filteredOn(c -> c.credor().startsWith("Consignado BB — Marisa"))
                .extracting("codigoConta").containsExactly("2.1.1.02");
        assertThat(previa.contratos()).filteredOn(c -> c.credor().startsWith("Cartão Magalu"))
                .extracting("codigoConta").containsExactly("2.1.2.03");

        List<ContratoImportado> revisados = pacote().inventarioPassivos().stream()
                .map(c -> c.credor().startsWith("Renegociação") ? c.comConta("2.2.1.01") : c)
                .toList();
        importacaoService.importar(pacote().comContratos(revisados), false);

        ContratoPassivo reneg = contratoRepository.findAll().stream()
                .filter(c -> c.getCredor().startsWith("Renegociação")).findFirst().orElseThrow();
        assertThat(reneg.getConta().getCodigo()).isEqualTo("2.2.1.01");
        assertThat(reneg.getInicioCarencia()).isEqualTo(LocalDate.of(2027, 5, 1));
    }

    @Test
    void simularNaoGravaNada() throws IOException {
        ImportacaoResultado previa = importacaoService.importar(pacote(), true);

        assertThat(previa.contasCriadas()).isEqualTo(32);
        assertThat(contaRepository.count()).isZero();
        assertThat(contratoRepository.count()).isZero();
        assertThat(lancamentoRepository.count()).isZero();
    }

    @Test
    void definirSaldoInicialRegravaAAberturaDoTitular() throws IOException {
        importacaoService.importar(pacote(), false);
        Long banco = contaRepository.findByCodigo("1.1.1.01").orElseThrow().getId();

        aberturaService.definirSaldoInicial(banco, Titularidade.COMUM, new BigDecimal("1500.00"));

        assertThat(contaService.saldo("1.1.1.01", ABERTURA)).isEqualByComparingTo("1500.00");
        Lancamento comum = aberturaService.abertura(Titularidade.COMUM).orElseThrow();
        assertThat(valor(comum, "2.3.1.01", Natureza.C)).isEqualByComparingTo("298.28");
        assertThat(contaService.saldo("2", ABERTURA)).isEqualByComparingTo(contaService.saldo("1", ABERTURA));
    }

    @Test
    void regravarAAberturaDuasVezesNaMesmaTransacaoNaoDuplicaPartidas() throws IOException {
        importacaoService.importar(pacote(), false);
        Long banco = contaRepository.findByCodigo("1.1.1.01").orElseThrow().getId();

        aberturaService.definirSaldoInicial(banco, Titularidade.COMUM, new BigDecimal("1500.00"));
        aberturaService.definirSaldoInicial(banco, Titularidade.COMUM, new BigDecimal("1600.00"));
        aberturaService.definirSaldoInicial(banco, Titularidade.COMUM, new BigDecimal("1700.00"));

        assertThat(contaService.saldo("1.1.1.01", ABERTURA)).isEqualByComparingTo("1700.00");
        assertThat(contaService.saldo("2", ABERTURA)).isEqualByComparingTo(contaService.saldo("1", ABERTURA));
    }

    @Test
    void passivoExigivelDaAberturaEhASomaDosContratosDeCadaConta() throws IOException {
        importacaoService.importar(pacote(), false);

        assertThat(contaService.saldo("2.1.1.01", ABERTURA)).isEqualByComparingTo("250872.10");
        assertThat(contaService.saldo("2.2.1.01", ABERTURA)).isEqualByComparingTo("0.00");
        for (String codigo : List.of("2.1.1.01", "2.1.1.02", "2.1.2.03", "2.1.3.01")) {
            BigDecimal contratos = contratoRepository.findAll().stream()
                    .filter(c -> c.getConta().getCodigo().equals(codigo))
                    .map(contratoService::saldoAtual)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            assertThat(contaService.saldo(codigo, ABERTURA)).as(codigo).isEqualByComparingTo(contratos);
        }
    }

    @Test
    void contratoEhReconhecidoPeloIdDoPacoteMesmoComOutroNumero() throws IOException {
        importacaoService.importar(pacote(), false);
        long contratos = contratoRepository.count();

        List<ContratoImportado> renumerados = pacote().inventarioPassivos().stream()
                .map(c -> new ContratoImportado(c.id(), c.credor(), c.contrato() + "-X", c.titularidade(), c.saldoDevedor(),
                        c.valorParcela(), c.parcelasAVencer(), c.taxaJurosMensalPct(), c.inicioCarencia(), c.status(), c.codigoConta(), c.formaDebito()))
                .toList();
        ImportacaoResultado segunda = importacaoService.importar(pacote().comContratos(renumerados), false);

        assertThat(segunda.contratosCriados()).isZero();
        assertThat(contratoRepository.count()).isEqualTo(contratos);
        assertThat(contratoRepository.findByIdExterno("DIV-01")).isPresent();
    }

    @Test
    void contratoSemIdNoPacoteBloqueiaACarga() throws IOException {
        List<ContratoImportado> contratos = new ArrayList<>(pacote().inventarioPassivos());
        ContratoImportado c = contratos.get(0);
        contratos.set(0, new ContratoImportado(null, c.credor(), c.contrato(), c.titularidade(), c.saldoDevedor(),
                c.valorParcela(), c.parcelasAVencer(), c.taxaJurosMensalPct(), c.inicioCarencia(), c.status(), c.codigoConta(), c.formaDebito()));

        assertThatThrownBy(() -> importacaoService.importar(pacote().comContratos(contratos), false))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTRATO_SEM_ID");
    }

    @Test
    void contratoSemStatusBloqueiaACargaCom422() throws IOException {
        List<ContratoImportado> contratos = new ArrayList<>(pacote().inventarioPassivos());
        ContratoImportado c = contratos.get(0);
        contratos.set(0, new ContratoImportado(c.id(), c.credor(), c.contrato(), c.titularidade(), c.saldoDevedor(),
                c.valorParcela(), c.parcelasAVencer(), c.taxaJurosMensalPct(), c.inicioCarencia(), null, c.codigoConta(), c.formaDebito()));

        assertThatThrownBy(() -> importacaoService.importar(pacote().comContratos(contratos), false))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("STATUS_INVALIDO");
    }

    @Test
    void titularidadeDesconhecidaBloqueiaACargaEmVezDeVirarComum() throws IOException {
        PacoteCargaInicial original = pacote();
        List<LancamentoImportado> lancamentos = new ArrayList<>(original.lancamentosIniciais());
        LancamentoImportado l = lancamentos.get(0);
        lancamentos.set(0, new LancamentoImportado(l.idExterno(), l.dataCompetencia(), "RAFAELL", l.categoria(),
                l.contaDebito(), l.contaCredito(), l.descricao(), l.valor()));

        assertThatThrownBy(() -> importacaoService.importar(original.comLancamentos(lancamentos), false))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("TITULARIDADE_INVALIDA");
    }

    @Test
    void lancamentoSemIdExternoBloqueiaACarga() throws IOException {
        PacoteCargaInicial original = pacote();
        List<LancamentoImportado> lancamentos = new ArrayList<>(original.lancamentosIniciais());
        LancamentoImportado l = lancamentos.get(0);
        lancamentos.set(0, new LancamentoImportado(null, l.dataCompetencia(), l.titularidade(), l.categoria(),
                l.contaDebito(), l.contaCredito(), l.descricao(), l.valor()));

        assertThatThrownBy(() -> importacaoService.importar(original.comLancamentos(lancamentos), false))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("LANCAMENTO_SEM_ID_EXTERNO");
    }

    @Test
    void reimportarNaoDesfazSaldoInicialAjustadoDepois() throws IOException {
        importacaoService.importar(pacote(), false);
        Long banco = contaRepository.findByCodigo("1.1.1.01").orElseThrow().getId();
        aberturaService.definirSaldoInicial(banco, Titularidade.COMUM, new BigDecimal("1500.00"));
        Long previdencia = contaRepository.findByCodigo("1.2.2.01").orElseThrow().getId();
        aberturaService.definirSaldoInicial(previdencia, Titularidade.RAFAEL, new BigDecimal("380000.00"));

        importacaoService.importar(pacote(), false);

        assertThat(contaService.saldo("1.1.1.01", ABERTURA)).isEqualByComparingTo("1500.00");
        assertThat(contaService.saldo("1.2.2.01", ABERTURA)).isEqualByComparingTo("380000.00");
        assertThat(contaService.saldo("2", ABERTURA)).isEqualByComparingTo(contaService.saldo("1", ABERTURA));
    }

    @Test
    void consignadosDoPacoteSaoMarcadosComoDescontoEmFolha() throws IOException {
        importacaoService.importar(pacote(), false);

        assertThat(contratoRepository.findAll()).filteredOn(ContratoPassivo::isDescontoEmFolha)
                .extracting(ContratoPassivo::getIdExterno).containsExactlyInAnyOrder("DIV-04", "DIV-05");
    }

    @Test
    void formaDeDebitoDoInventarioDecideODescontoEmFolha() throws IOException {
        List<ContratoImportado> contratos = new ArrayList<>(pacote().inventarioPassivos());
        ContratoImportado salario = contratos.get(0);
        ContratoImportado consignado = contratos.get(4);
        contratos.set(0, new ContratoImportado(salario.id(), "FUSESC", salario.contrato(), salario.titularidade(),
                salario.saldoDevedor(), salario.valorParcela(), salario.parcelasAVencer(), salario.taxaJurosMensalPct(),
                salario.inicioCarencia(), salario.status(), salario.codigoConta(), "Folha de Pagamento"));
        contratos.set(4, new ContratoImportado(consignado.id(), consignado.credor(), consignado.contrato(),
                consignado.titularidade(), consignado.saldoDevedor(), consignado.valorParcela(), consignado.parcelasAVencer(),
                consignado.taxaJurosMensalPct(), consignado.inicioCarencia(), consignado.status(), consignado.codigoConta(),
                "Conta Corrente"));

        importacaoService.importar(pacote().comContratos(contratos), false);

        assertThat(contratoRepository.findAll()).filteredOn(ContratoPassivo::isDescontoEmFolha)
                .extracting(ContratoPassivo::getIdExterno).containsExactlyInAnyOrder("DIV-01", "DIV-04");
    }

    @Test
    void sinteticasDoPacoteDaoTituloAosGrupos() {
        contaService.criar(new ContaRequest("3.8.1.01", "Conta já existente", ClassificacaoDfc.OPERACIONAL, null, null));
        contaService.criar(new ContaRequest("3.1.1.01", "Aluguel e Condomínio", ClassificacaoDfc.OPERACIONAL, null, null));
        contaRepository.findByCodigo("3.1").orElseThrow().setTitulo("Casa");
        List<ContaImportada> plano = List.of(
                new ContaImportada("3.9.1.01", "Conta nova", "COMUM", "OPERACIONAL", "CAIXA", BigDecimal.ZERO),
                new ContaImportada("3.9.1", "Subgrupo do pacote", null, null, null, null),
                new ContaImportada("3.9", "Grupo do pacote", null, null, null, null),
                new ContaImportada("3.8", "Título do pacote", null, null, null, null),
                new ContaImportada("3.1", "Habitação, Utilidades e Comunicações", null, null, null, null));

        importacaoService.importar(new PacoteCargaInicial(null, plano, null, null), false);

        assertThat(contaRepository.findByCodigo("3.9").orElseThrow().getTitulo()).isEqualTo("Grupo do pacote");
        assertThat(contaRepository.findByCodigo("3.9.1").orElseThrow().getTitulo()).isEqualTo("Subgrupo do pacote");
        assertThat(contaRepository.findByCodigo("3.9.1").orElseThrow().getTipo()).isEqualTo(TipoConta.SINTETICA);
        assertThat(contaRepository.findByCodigo("3.9.1.01").orElseThrow().getPai().getCodigo()).isEqualTo("3.9.1");
        // "Grupo 3.8" genérico é trocado; título editado à mão fica
        assertThat(contaRepository.findByCodigo("3.8").orElseThrow().getTitulo()).isEqualTo("Título do pacote");
        assertThat(contaRepository.findByCodigo("3.1").orElseThrow().getTitulo()).isEqualTo("Casa");
    }

    @Test
    void sinteticasNovasDoPcfTemTituloOficial() {
        assertThat(TitulosSinteticas.de("2.1.5")).isEqualTo("Fornecedores e Contas a Pagar");
        assertThat(TitulosSinteticas.de("3.7")).isEqualTo("Educação e Desenvolvimento");
        assertThat(TitulosSinteticas.de("3.7.1")).isEqualTo("Educação Escolar");
        assertThat(TitulosSinteticas.de("3.7.2")).isEqualTo("Desenvolvimento Profissional");
    }

    private PacoteCargaInicial pacote() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/carga/pacote-carga-inicial-2027.json")) {
            return objectMapper.readValue(in, PacoteCargaInicial.class);
        }
    }

    private static BigDecimal valor(Lancamento lancamento, String codigo, Natureza natureza) {
        return lancamento.getPartidas().stream()
                .filter(p -> p.getConta().getCodigo().equals(codigo) && p.getNatureza() == natureza)
                .map(Partida::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
