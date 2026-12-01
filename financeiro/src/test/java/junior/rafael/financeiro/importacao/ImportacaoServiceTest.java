package junior.rafael.financeiro.importacao;

import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.ContratoImportado;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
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
