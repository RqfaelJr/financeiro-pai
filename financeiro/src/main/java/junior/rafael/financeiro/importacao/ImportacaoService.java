package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.ImportacaoResultado.AberturaResumo;
import junior.rafael.financeiro.importacao.ImportacaoResultado.ContratoPrevia;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.ContaImportada;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.ContratoImportado;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.LancamentoImportado;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.LancamentoService;

import static junior.rafael.financeiro.service.AberturaService.CONTA_PL;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Importa o pacote de carga inicial do protótipo: plano de contas, abertura por titular,
 * inventário de passivos e lançamentos. Tudo numa transação; a simulação é revertida ao final.
 */
@Service
public class ImportacaoService {

    private final ContaService contaService;
    private final ContaRepository contaRepository;
    private final AberturaService aberturaService;
    private final ContratoService contratoService;
    private final ContratoPassivoRepository contratoRepository;
    private final LancamentoService lancamentoService;
    private final LancamentoRepository lancamentoRepository;
    private final TransactionTemplate transacao;
    private final TransactionTemplate transacaoSimulada;

    public ImportacaoService(ContaService contaService, ContaRepository contaRepository, AberturaService aberturaService,
                             ContratoService contratoService, ContratoPassivoRepository contratoRepository,
                             LancamentoService lancamentoService, LancamentoRepository lancamentoRepository,
                             PlatformTransactionManager transactionManager) {
        this.contaService = contaService;
        this.contaRepository = contaRepository;
        this.aberturaService = aberturaService;
        this.contratoService = contratoService;
        this.contratoRepository = contratoRepository;
        this.lancamentoService = lancamentoService;
        this.lancamentoRepository = lancamentoRepository;
        this.transacao = new TransactionTemplate(transactionManager);
        this.transacaoSimulada = new TransactionTemplate(transactionManager);
        this.transacaoSimulada.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Importa um CSV individual (separador ";") pelas mesmas regras do pacote JSON. */
    public ImportacaoResultado importarCsv(TipoCsv tipo, String conteudo, boolean simular) {
        return importar(LeitorCsv.pacote(tipo, conteudo), simular);
    }

    public ImportacaoResultado importar(PacoteCargaInicial pacote, boolean simular) {
        if (simular) {
            return transacaoSimulada.execute(status -> {
                ImportacaoResultado resultado = executar(pacote, true);
                status.setRollbackOnly();
                return resultado;
            });
        }
        return transacao.execute(status -> executar(pacote, false));
    }

    private ImportacaoResultado executar(PacoteCargaInicial pacote, boolean simulacao) {
        List<ContaImportada> plano = contasDasClasses1a4(pacote);
        List<ContratoImportado> inventario = Objects.requireNonNullElse(pacote.inventarioPassivos(), List.of());
        List<LancamentoImportado> lancamentos = Objects.requireNonNullElse(pacote.lancamentosIniciais(), List.of());
        validarContratosContraPassivo(plano, inventario);
        validarChavesETitulares(plano, inventario, lancamentos);

        importarSinteticas(pacote);
        int contasCriadas = importarContas(plano);
        importarAberturas(plano);
        List<ContratoPrevia> contratos = new ArrayList<>();
        int contratosCriados = importarContratos(inventario, dataBase(pacote), contratos);

        int lancamentosCriados = 0;
        int ignorados = 0;
        for (LancamentoImportado l : lancamentos) {
            if (lancamentoRepository.existsByIdExterno(l.idExterno())) {
                ignorados++;
                continue;
            }
            Conta debito = contaPorTexto(l.contaDebito());
            Conta credito = contaPorTexto(l.contaCredito());
            lancamentoService.criar(new LancamentoRequest(l.dataCompetencia(), l.descricao(), titular(l, debito, credito),
                    l.categoria(), l.idExterno(), List.of(
                    new PartidaRequest(debito.getId(), Natureza.D, l.valor()),
                    new PartidaRequest(credito.getId(), Natureza.C, l.valor()))),
                    OrigemLancamento.IMPORTACAO);
            lancamentosCriados++;
        }
        return new ImportacaoResultado(simulacao, contasCriadas, contratosCriados, lancamentosCriados, ignorados,
                resumoDasAberturas(), contratos);
    }

    /** Tudo o que tornaria a reimportação não idempotente ou mudaria o titular em silêncio é recusado antes de gravar. */
    private static void validarChavesETitulares(List<ContaImportada> plano, List<ContratoImportado> inventario,
                                                List<LancamentoImportado> lancamentos) {
        plano.forEach(c -> titularidade(c.titularidade()));
        for (ContratoImportado c : inventario) {
            if (c.id() == null || c.id().isBlank()) {
                throw new RegraContabilException("CONTRATO_SEM_ID", "Contrato " + c.credor() + " sem id no pacote");
            }
            titularidade(c.titularidade());
            status(c);
        }
        for (LancamentoImportado l : lancamentos) {
            if (l.idExterno() == null || l.idExterno().isBlank()) {
                throw new RegraContabilException("LANCAMENTO_SEM_ID_EXTERNO",
                        "Lançamento \"" + l.descricao() + "\" sem idExterno: a reimportação o duplicaria");
            }
            titularidade(l.titularidade());
        }
    }

    /**
     * O total dos contratos precisa bater com a dívida do plano de contas (2.1 + 2.2, sem os valores de terceiros
     * 2.1.4.x, que não têm contrato). Só confere quando o
     * pacote traz plano e inventário juntos; um CSV só de contratos ou só de contas não tem com o que comparar.
     */
    private static void validarContratosContraPassivo(List<ContaImportada> plano, List<ContratoImportado> inventario) {
        if (plano.isEmpty() || inventario.isEmpty()) {
            return;
        }
        BigDecimal exigivel = plano.stream()
                .filter(c -> c.codigo().startsWith("2.1.") || c.codigo().startsWith("2.2."))
                .filter(c -> !c.codigo().startsWith("2.1.4."))
                .map(c -> valor(c.saldoInicial()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal contratos = inventario.stream()
                .map(c -> valor(c.saldoDevedor()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (exigivel.compareTo(contratos) != 0) {
            throw new RegraContabilException("CONTRATOS_DIVERGENTES_DO_PASSIVO",
                    "Soma dos contratos (" + contratos + ") difere do passivo exigível do plano de contas (" + exigivel + ")");
        }
    }

    /**
     * Sintéticas do pacote (níveis 1 a 3) entram com o título que vieram, pais antes dos filhos; as que faltarem no
     * pacote são criadas pelo sistema com o título do PCF ({@code TitulosSinteticas}).
     */
    private void importarSinteticas(PacoteCargaInicial pacote) {
        Objects.requireNonNullElse(pacote.planoContas(), List.<ContaImportada>of()).stream()
                .filter(c -> c.codigo() != null && !c.codigo().isBlank() && "1234".indexOf(c.codigo().trim().charAt(0)) >= 0)
                .filter(c -> c.codigo().trim().split("\\.").length < 4)
                .filter(c -> c.titulo() != null && !c.titulo().isBlank())
                .sorted(Comparator.comparing(c -> c.codigo().trim()))
                .forEach(c -> contaService.tituloDaSintetica(c.codigo().trim(), c.titulo().trim()));
    }

    private int importarContas(List<ContaImportada> plano) {
        int criadas = 0;
        for (ContaImportada c : plano) {
            if (contaRepository.findByCodigo(c.codigo()).isEmpty()) {
                contaService.criar(new ContaRequest(c.codigo(), c.titulo(), dfc(c.classificacaoDfc()), regime(c.regime()),
                        titularidade(c.titularidade()), c.gastoVariavel()));
                criadas++;
            }
        }
        return criadas;
    }

    /**
     * Saldos de ativo e de valores de terceiros (2.1.4.x) entram na abertura do titular. Uma conta que já está em
     * alguma abertura não é tocada, para que a reimportação não desfaça o saldo ajustado depois pela tela de saldo
     * inicial. A dívida não vem daqui: entra com os contratos.
     */
    private void importarAberturas(List<ContaImportada> plano) {
        Set<Conta> jaNaAbertura = new HashSet<>();
        Map<Titularidade, Map<Conta, BigDecimal>> porTitular = new EnumMap<>(Titularidade.class);
        for (Titularidade t : Titularidade.values()) {
            Map<Conta, BigDecimal> saldos = aberturaService.saldosIniciais(t);
            jaNaAbertura.addAll(saldos.keySet());
            porTitular.put(t, saldos);
        }
        Set<Titularidade> alterados = EnumSet.noneOf(Titularidade.class);
        plano.stream()
                .filter(c -> c.codigo().startsWith("1.") || c.codigo().startsWith("2.1.4."))
                .filter(c -> valor(c.saldoInicial()).signum() != 0)
                .forEach(c -> {
                    Conta conta = contaPorCodigo(c.codigo());
                    if (jaNaAbertura.add(conta)) {
                        Titularidade titular = titularidade(c.titularidade());
                        porTitular.get(titular).put(conta, c.saldoInicial());
                        alterados.add(titular);
                    }
                });
        alterados.forEach(t -> aberturaService.regravar(t, porTitular.get(t)));
    }

    private List<AberturaResumo> resumoDasAberturas() {
        List<AberturaResumo> resumos = new ArrayList<>();
        for (Titularidade t : Titularidade.values()) {
            aberturaService.abertura(t).ifPresent(l -> resumos.add(new AberturaResumo(t, l.getPartidas().stream()
                    .filter(p -> p.getConta().getCodigo().equals(CONTA_PL))
                    .map(p -> p.getNatureza() == Natureza.C ? p.getValor() : p.getValor().negate())
                    .reduce(BigDecimal.ZERO, BigDecimal::add))));
        }
        return resumos;
    }

    /** Contratos são reconhecidos pelo id do pacote (DIV-01…); cada um criado entra na abertura do titular. */
    private int importarContratos(List<ContratoImportado> inventario, LocalDate dataBase, List<ContratoPrevia> previas) {
        int criados = 0;
        for (ContratoImportado c : inventario) {
            String codigoConta = c.codigoConta() != null ? c.codigoConta() : contaSugerida(c);
            boolean existe = contratoRepository.findByIdExterno(c.id()).isPresent();
            previas.add(new ContratoPrevia(c.credor(), c.contrato(), titularidade(c.titularidade()), c.saldoDevedor(),
                    codigoConta, existe));
            if (existe) {
                continue;
            }
            Conta conta = contaPorCodigo(codigoConta);
            contratoService.criar(new ContratoRequest(c.credor(), c.contrato(), conta.getId(), titularidade(c.titularidade()),
                    c.saldoDevedor(), c.saldoDevedor(), c.valorParcela(), c.parcelasAVencer(), c.taxaJurosMensalPct(),
                    mes(c.inicioCarencia()), status(c), dataBase, null, null, descontoEmFolha(c)))
                    .setIdExterno(c.id());
            criados++;
        }
        return criados;
    }

    /** A forma de débito da planilha decide; sem ela (pacote do protótipo), vale o nome do credor. */
    private static boolean descontoEmFolha(ContratoImportado c) {
        if (c.formaDebito() != null && !c.formaDebito().isBlank()) {
            return normalizar(c.formaDebito()).contains("folha");
        }
        return normalizar(c.credor()).contains("consignado");
    }

    private static StatusContrato status(ContratoImportado c) {
        try {
            return StatusContrato.valueOf(c.status().trim().toUpperCase(Locale.ROOT));
        } catch (NullPointerException | IllegalArgumentException e) {
            throw new RegraContabilException("STATUS_INVALIDO", "Contrato " + c.id() + " com status inválido: " + c.status());
        }
    }

    /** Sugestão inicial de conta para cada contrato; o usuário confirma ou troca na prévia. */
    static String contaSugerida(ContratoImportado c) {
        String credor = normalizar(c.credor());
        if ("ATRASADO_ACORDO".equals(c.status())) {
            return "2.1.3.01";
        }
        if (credor.contains("magalu")) {
            return "2.1.2.03";
        }
        if (credor.contains("nubank")) {
            return "2.1.2.02";
        }
        if (credor.contains("ourocard")) {
            return "2.1.2.01";
        }
        if ("MARISA".equals(c.titularidade())) {
            return "2.1.1.02";
        }
        return "2.1.1.01";
    }

    private Conta contaPorTexto(String texto) {
        return contaPorCodigo(texto == null ? "" : texto.trim().split("\\s+")[0]);
    }

    private Conta contaPorCodigo(String codigo) {
        return contaRepository.findByCodigo(codigo)
                .orElseThrow(() -> new RegraContabilException("CONTA_INEXISTENTE", "Conta " + codigo + " não existe no plano de contas"));
    }

    private static List<ContaImportada> contasDasClasses1a4(PacoteCargaInicial pacote) {
        return Objects.requireNonNullElse(pacote.planoContas(), List.<ContaImportada>of()).stream()
                .filter(c -> c.codigo() != null && "1234".indexOf(c.codigo().charAt(0)) >= 0)
                .filter(c -> c.codigo().split("\\.").length == 4) // sintéticas entram por importarSinteticas
                .toList();
    }

    private static LocalDate dataBase(PacoteCargaInicial pacote) {
        return pacote.metadata() != null && pacote.metadata().dataBase() != null
                ? pacote.metadata().dataBase()
                : AberturaService.DATA_ABERTURA;
    }

    /** Início da carência: AAAA-MM, AAAA-MM-DD, MM/AAAA ou DD/MM/AAAA. */
    private static LocalDate mes(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String t = texto.trim();
        try {
            if (t.contains("/")) {
                String[] p = t.split("/");
                return p.length == 2
                        ? LocalDate.of(Integer.parseInt(p[1]), Integer.parseInt(p[0]), 1)
                        : LocalDate.of(Integer.parseInt(p[2]), Integer.parseInt(p[1]), Integer.parseInt(p[0]));
            }
            return LocalDate.parse(t.length() == 7 ? t + "-01" : t);
        } catch (RuntimeException e) {
            throw new RegraContabilException("CSV_INVALIDO", "inicioCarencia ilegível: \"" + texto
                    + "\" (use AAAA-MM, MM/AAAA ou DD/MM/AAAA)");
        }
    }

    private static ClassificacaoDfc dfc(String texto) {
        String t = normalizar(texto);
        if (t.contains("invest")) {
            return ClassificacaoDfc.INVESTIMENTO;
        }
        if (t.contains("financ")) {
            return ClassificacaoDfc.FINANCIAMENTO;
        }
        if (t.contains("operac")) {
            return ClassificacaoDfc.OPERACIONAL;
        }
        return ClassificacaoDfc.NAO_SE_APLICA;
    }

    private static Regime regime(String texto) {
        try {
            return texto == null ? null : Regime.valueOf(texto.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Sem titular informado (layout Realizado), vale a titularidade sugerida da conta de receita ou despesa. */
    private static Titularidade titular(LancamentoImportado l, Conta debito, Conta credito) {
        if (l.titularidade() != null && !l.titularidade().isBlank()) {
            return titularidade(l.titularidade());
        }
        Conta resultado = debito.classe() == 1 ? credito : debito;
        return resultado.getTitularidadeSugerida() != null ? resultado.getTitularidadeSugerida() : Titularidade.COMUM;
    }

    /** Sem titular no pacote vale COMUM; um titular desconhecido é erro de digitação e bloqueia a carga. */
    private static Titularidade titularidade(String texto) {
        if (texto == null || texto.isBlank()) {
            return Titularidade.COMUM;
        }
        try {
            return Titularidade.valueOf(texto.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new RegraContabilException("TITULARIDADE_INVALIDA", "Titularidade desconhecida no pacote: " + texto);
        }
    }

    private static BigDecimal valor(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }
}
