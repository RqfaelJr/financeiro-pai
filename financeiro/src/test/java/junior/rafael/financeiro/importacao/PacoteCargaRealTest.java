package junior.rafael.financeiro.importacao;

import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.service.RelatorioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** O pacote que vai ao banco em 01/01/2027 (carga/ na raiz do repositório) importa e fecha o BP de abertura. */
@IntegrationTest
class PacoteCargaRealTest {

    static final Path PACOTE = Path.of("../carga/pacote-carga-inicial-2027.json");
    /** Pacote com os dados reais: só existe na máquina da família (fora do Git); sem ele o teste é pulado. */
    static final Path PACOTE_REAL = Path.of("../carga/pacote-carga-inicial-2027-real.json");
    static final LocalDate ABERTURA = LocalDate.of(2027, 1, 1);

    @Autowired
    ImportacaoService importacaoService;
    @Autowired
    RelatorioService relatorioService;
    @Autowired
    ContaRepository contaRepository;
    @Autowired
    ContratoPassivoRepository contratoRepository;
    @Autowired
    ObjectMapper objectMapper;

    @Test
    void pacoteRealFechaOBalancoDeAberturaEmTodasAsVisoes() throws Exception {
        ImportacaoResultado resultado = importacaoService.importar(
                objectMapper.readValue(Files.readString(PACOTE), PacoteCargaInicial.class), false);

        assertThat(resultado.lancamentosCriados()).isZero();
        assertThat(contaRepository.findByCodigo("1.1.3.01")).isPresent();
        assertThat(contaRepository.findByCodigo("4.3.2.01")).isPresent();
        // Norma 3 ("Separação de Contas"): contas próprias para os gastos variáveis
        assertThat(contaRepository.findAll()).filteredOn(c -> c.isGastoVariavel())
                .extracting(c -> c.getCodigo())
                .containsExactlyInAnyOrder("3.2.2.03", "3.3.2.01", "3.4.2.01", "3.6.1.03");

        // Inventário da planilha: 11 contratos (fatura Magalu quitada em 20/12, fora para bater com a aba 6); consignados
        // BB e empréstimos Fusesc descontados em folha
        assertThat(contratoRepository.count()).isEqualTo(11);
        assertThat(contratoRepository.findByIdExterno("DIV-02")).isEmpty();
        // PCF v1.3: cartões Nubank e Magalu saem do plano (recriados se houver fatura); Ourocard fica
        assertThat(contaRepository.findByCodigo("2.1.2.02")).isEmpty();
        assertThat(contaRepository.findByCodigo("2.1.2.03")).isEmpty();
        assertThat(contaRepository.findByCodigo("2.1.2.01")).isPresent();
        assertThat(contratoRepository.findAll()).filteredOn(ContratoPassivo::isDescontoEmFolha)
                .extracting(ContratoPassivo::getIdExterno)
                .containsExactlyInAnyOrder("DIV-03", "DIV-04", "DIV-05", "DIV-07", "DIV-08", "DIV-09");
        // Crédito Salário: a parcela cobre os juros do mês (7.513,19 × 6,81% = 511,65 < 524,22)
        ContratoPassivo salario = contratoRepository.findByIdExterno("DIV-01").orElseThrow();
        assertThat(salario.getSaldoDevedorInicial().multiply(salario.getTaxaMensal()).movePointLeft(2))
                .isLessThan(salario.getValorParcela());

        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(ABERTURA, null);
        // BB, VA e recursos de terceiros com saldos fictícios (carga/LEIA-ME.md)
        assertThat(bp.totalAtivo()).isEqualByComparingTo("395200.93");
        // 11 contratos + 2.1.4.01, espelho dos recursos de terceiros (1.1.5.01), sem contrato
        assertThat(bp.totalPassivo()).isEqualByComparingTo("333727.57");
        assertThat(bp.passivoCirculante()).filteredOn(l -> l.codigo().equals("2.1.4.01"))
                .singleElement().satisfies(l -> assertThat(l.valor()).isEqualByComparingTo("1000"));
        assertThat(bp.ativo()).filteredOn(l -> l.codigo().equals("1.1.5.01"))
                .singleElement().satisfies(l -> assertThat(l.valor()).isEqualByComparingTo("1000"));
        assertThat(bp.totalPatrimonioLiquido()).isEqualByComparingTo("61473.36");

        BigDecimal somaDosTitulares = BigDecimal.ZERO;
        for (Titularidade t : Titularidade.values()) {
            BalancoPatrimonialResponse doTitular = relatorioService.balancoPatrimonial(ABERTURA, t);
            assertThat(doTitular.totalAtivo()).isEqualByComparingTo(doTitular.totalPassivoEPatrimonioLiquido());
            somaDosTitulares = somaDosTitulares.add(doTitular.totalPatrimonioLiquido());
        }
        assertThat(somaDosTitulares).isEqualByComparingTo(bp.totalPatrimonioLiquido());
    }

    /**
     * O pacote real importa e o BP de abertura bate com o próprio pacote: ativo = soma dos saldos da classe 1, passivo =
     * contratos + valores de terceiros (2.1.4.x) e PL = saldo de 2.3.1.01. Nenhum valor real fica no código.
     */
    @Test
    void pacoteRealDaMaquinaFechaComOsSaldosDoProprioArquivo() throws Exception {
        assumeTrue(Files.exists(PACOTE_REAL), "sem carga/pacote-carga-inicial-2027-real.json nesta máquina");
        PacoteCargaInicial pacote = objectMapper.readValue(Files.readString(PACOTE_REAL), PacoteCargaInicial.class);

        importacaoService.importar(pacote, false);

        BigDecimal ativo = somaDoPlano(pacote, "1.");
        BigDecimal terceiros = somaDoPlano(pacote, "2.1.4.");
        BigDecimal contratos = pacote.inventarioPassivos().stream().map(PacoteCargaInicial.ContratoImportado::saldoDevedor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(ABERTURA, null);
        assertThat(bp.equilibrado()).isTrue();
        assertThat(bp.totalAtivo()).isEqualByComparingTo(ativo);
        assertThat(bp.totalPassivo()).isEqualByComparingTo(contratos.add(terceiros));
        assertThat(bp.totalPatrimonioLiquido()).isEqualByComparingTo(somaDoPlano(pacote, "2.3.1."));
    }

    private static BigDecimal somaDoPlano(PacoteCargaInicial pacote, String prefixo) {
        return pacote.planoContas().stream().filter(c -> c.codigo().startsWith(prefixo) && c.saldoInicial() != null)
                .map(PacoteCargaInicial.ContaImportada::saldoInicial).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
