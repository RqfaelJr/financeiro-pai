package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.domain.cim.LinhaCim;
import junior.rafael.financeiro.domain.cim.LogConciliacaoCim;
import junior.rafael.financeiro.domain.cim.RegistroCim;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RecursoNaoEncontradoException;
import junior.rafael.financeiro.importacao.ImportacaoCimResultado.Conferencia;
import junior.rafael.financeiro.importacao.ImportacaoCimResultado.MesCim;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.repository.LogConciliacaoCimRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.repository.RegistroCimRepository;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.PeriodoService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Integração CIM / FCCP em regime de caixa estrito (MGS v1.9, 4.4.1). Do CIM só o PIX efetivamente transferido entra
 * no SCF, como receita 4.1.1.02 contra 1.1.1.01 (titular MARISA); saldos, saldo bancário da Marisa e repasse previsto
 * ficam no FCCP. A recomposição do consignado BB da Marisa segue pela transitória 1.1.3.01 no pagamento da parcela, fora
 * daqui. Registros importados nunca são apagados: retificação vira versão nova e tudo vai para o log de conciliação.
 */
@Service
public class ImportacaoCimService {

    static final String CONTA_BANCO = "1.1.1.01";
    static final String CONTA_RECEITA_MARISA = "4.1.1.02";

    private final RegistroCimRepository registroRepository;
    private final LogConciliacaoCimRepository logRepository;
    private final PartidaRepository partidaRepository;
    private final LancamentoRepository lancamentoRepository;
    private final ContaRepository contaRepository;
    private final LancamentoService lancamentoService;
    private final PeriodoService periodoService;
    private final TransactionTemplate transacao;
    private final TransactionTemplate transacaoSimulada;

    public ImportacaoCimService(RegistroCimRepository registroRepository, LogConciliacaoCimRepository logRepository,
                                PartidaRepository partidaRepository, LancamentoRepository lancamentoRepository,
                                ContaRepository contaRepository, LancamentoService lancamentoService,
                                PeriodoService periodoService, PlatformTransactionManager transactionManager) {
        this.registroRepository = registroRepository;
        this.logRepository = logRepository;
        this.partidaRepository = partidaRepository;
        this.lancamentoRepository = lancamentoRepository;
        this.contaRepository = contaRepository;
        this.lancamentoService = lancamentoService;
        this.periodoService = periodoService;
        this.transacao = new TransactionTemplate(transactionManager);
        this.transacaoSimulada = new TransactionTemplate(transactionManager);
        this.transacaoSimulada.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /** Com simular=true devolve a prévia (versões, lançamento do PIX e conferências) sem gravar nada. */
    public ImportacaoCimResultado importar(String conteudo, boolean simular) {
        List<LinhaCim> linhas = new ArrayList<>(LeitorCim.ler(conteudo));
        linhas.sort(Comparator.comparing(LinhaCim::mesReferencia));
        if (simular) {
            return transacaoSimulada.execute(status -> {
                ImportacaoCimResultado r = executar(linhas, true);
                status.setRollbackOnly();
                return r;
            });
        }
        return transacao.execute(status -> executar(linhas, false));
    }

    private ImportacaoCimResultado executar(List<LinhaCim> linhas, boolean simulacao) {
        Map<LocalDate, BigDecimal> saldoFinalNoArquivo = new HashMap<>();
        List<MesCim> meses = new ArrayList<>();
        for (LinhaCim l : linhas) {
            LocalDate mes = l.mesReferencia();
            Optional<RegistroCim> vigente = registroRepository.findFirstByMesReferenciaOrderByVersaoDesc(mes);
            RegistroCim registro;
            String situacao;
            if (vigente.isPresent() && vigente.get().getLinhaOriginal().equals(l.linhaOriginal())) {
                registro = vigente.get();
                situacao = "SEM_ALTERACAO";
                log(mes, registro, "SEM_ALTERACAO", true, "Mês reenviado sem mudança (versão " + registro.getVersao() + ")");
            } else {
                int versao = vigente.map(r -> r.getVersao() + 1).orElse(1);
                registro = registroRepository.save(new RegistroCim(l, versao));
                situacao = vigente.isPresent() ? "RETIFICADO" : "NOVO";
                log(mes, registro, vigente.isPresent() ? "RETIFICACAO" : "VERSAO_NOVA", true, vigente.isPresent()
                        ? "Retificação do FCCP: versão " + versao + " substitui a " + vigente.get().getVersao()
                        + " (a anterior fica registrada)" : "Primeira importação do mês");
            }
            String lancamento = lancarPix(registro);
            List<Conferencia> conferencias = conferencias(registro, saldoFinalNoArquivo);
            conferencias.forEach(c -> log(mes, registro, c.codigo(), c.ok(), c.mensagem()));
            if (l.saldoFinal() != null) {
                saldoFinalNoArquivo.put(mes, l.saldoFinal());
            }
            meses.add(new MesCim(YearMonth.from(mes).toString(), registro.getVersao(), situacao,
                    registro.getPixEfetivamenteTransferido(), registro.getRepassePrevisto(), pixNoBanco(YearMonth.from(mes)),
                    lancamento, conferencias));
        }
        return new ImportacaoCimResultado(simulacao, meses);
    }

    /**
     * Lança o PIX (D 1.1.1.01 / C 4.1.1.02, titular MARISA) quando o mês ainda não tem esse registro no banco. Se já
     * houver PIX lançado (pelo extrato), não duplica: a conferência (a) compara os valores.
     */
    private String lancarPix(RegistroCim r) {
        YearMonth mes = YearMonth.from(r.getMesReferencia());
        String idExterno = "CIM-" + mes;
        if (r.getPixEfetivamenteTransferido().signum() <= 0) {
            return "SEM_PIX";
        }
        if (pixNoBanco(mes).signum() != 0 || lancamentoRepository.existsByIdExterno(idExterno)) {
            return "JA_LANCADO";
        }
        if (periodoService.estaFechado(mes.atDay(1))) {
            log(r.getMesReferencia(), r, "LANCAMENTO_PIX", false, "Mês fechado no SCF: o PIX não foi lançado; reabra o mês "
                    + "ou lance por estorno/ajuste no mês aberto");
            return "MES_FECHADO";
        }
        LocalDate data = r.getDataFechamento() != null && YearMonth.from(r.getDataFechamento()).equals(mes)
                ? r.getDataFechamento() : mes.atEndOfMonth();
        lancamentoService.criar(new LancamentoRequest(data, "PIX Marisa — CIM " + String.format("%02d/%d",
                mes.getMonthValue(), mes.getYear()), Titularidade.MARISA, null, idExterno, List.of(
                new PartidaRequest(conta(CONTA_BANCO).getId(), Natureza.D, r.getPixEfetivamenteTransferido()),
                new PartidaRequest(conta(CONTA_RECEITA_MARISA).getId(), Natureza.C, r.getPixEfetivamenteTransferido()))),
                OrigemLancamento.IMPORTACAO);
        log(r.getMesReferencia(), r, "LANCAMENTO_PIX", true, "PIX de R$ " + r.getPixEfetivamenteTransferido()
                + " lançado em " + data + " (" + idExterno + ")");
        return "CRIADO";
    }

    private List<Conferencia> conferencias(RegistroCim r, Map<LocalDate, BigDecimal> saldoFinalNoArquivo) {
        YearMonth mes = YearMonth.from(r.getMesReferencia());
        List<Conferencia> lista = new ArrayList<>();
        lista.add(pixXBanco(r));
        BigDecimal previsto = r.getRepassePrevisto();
        boolean repasseOk = previsto == null || previsto.compareTo(r.getPixEfetivamenteTransferido()) == 0;
        lista.add(new Conferencia("REPASSE_X_PIX", repasseOk, repasseOk ? "Repasse previsto igual ao PIX transferido"
                : "Repasse previsto R$ " + previsto + " × PIX transferido R$ " + r.getPixEfetivamenteTransferido()));
        LocalDate anterior = mes.minusMonths(1).atDay(1);
        BigDecimal saldoAnterior = saldoFinalNoArquivo.containsKey(anterior) ? saldoFinalNoArquivo.get(anterior)
                : registroRepository.findFirstByMesReferenciaOrderByVersaoDesc(anterior).map(RegistroCim::getSaldoFinal)
                .orElse(null);
        if (saldoAnterior == null || r.getSaldoInicial() == null) {
            lista.add(new Conferencia("CONTINUIDADE", true, "Sem saldo final do mês anterior para comparar"));
        } else {
            boolean ok = saldoAnterior.compareTo(r.getSaldoInicial()) == 0;
            lista.add(new Conferencia("CONTINUIDADE", ok, ok ? "saldo_inicial igual ao saldo_final do mês anterior"
                    : "saldo_inicial R$ " + r.getSaldoInicial() + " ≠ saldo_final do mês anterior R$ " + saldoAnterior));
        }
        return lista;
    }

    private Conferencia pixXBanco(RegistroCim r) {
        BigDecimal noBanco = pixNoBanco(YearMonth.from(r.getMesReferencia()));
        boolean ok = noBanco.compareTo(r.getPixEfetivamenteTransferido()) == 0;
        return new Conferencia("PIX_X_BANCO", ok, ok ? "PIX do CIM bate com o lançado em 1.1.1.01"
                : "PIX do CIM R$ " + r.getPixEfetivamenteTransferido() + " × lançado em 1.1.1.01 contra 4.1.1.02 R$ " + noBanco);
    }

    /** PIX da Marisa no banco no mês: efeito em 1.1.1.01 dos lançamentos contra 4.1.1.02, líquido de estornos. */
    private BigDecimal pixNoBanco(YearMonth mes) {
        return partidaRepository.efeitoNoBancoContraReceita(mes.atDay(1), mes.atEndOfMonth(), CONTA_BANCO,
                CONTA_RECEITA_MARISA, Natureza.D);
    }

    /** Alerta do fechamento (MGS v1.9, 4.2, camada 2): CIM do mês importado e PIX batendo com 1.1.1.01. */
    @Transactional(readOnly = true)
    public Conferencia conferenciaDoMes(YearMonth mes) {
        return registroRepository.findFirstByMesReferenciaOrderByVersaoDesc(mes.atDay(1))
                .map(this::pixXBanco)
                .orElse(new Conferencia("PIX_X_BANCO", false, "CIM de " + String.format("%02d/%d", mes.getMonthValue(),
                        mes.getYear()) + " ainda não importado (Importação / Exportação)"));
    }

    /** Situação do exercício: versão vigente de cada mês com a conferência (a) ao vivo, e o log de conciliação. */
    @Transactional(readOnly = true)
    public SituacaoCim situacao(int exercicio) {
        LocalDate inicio = LocalDate.of(exercicio, 1, 1);
        LocalDate fim = LocalDate.of(exercicio, 12, 31);
        Map<LocalDate, RegistroCim> vigentes = new java.util.TreeMap<>();
        registroRepository.findByMesReferenciaBetweenOrderByMesReferenciaAscVersaoAsc(inicio, fim)
                .forEach(r -> vigentes.put(r.getMesReferencia(), r));
        List<SituacaoCim.Mes> meses = vigentes.values().stream().map(r -> new SituacaoCim.Mes(
                YearMonth.from(r.getMesReferencia()).toString(), r.getVersao(), r.getStatusMes(), r.getRepassePrevisto(),
                r.getPixEfetivamenteTransferido(), pixNoBanco(YearMonth.from(r.getMesReferencia())), r.getSaldoInicial(),
                r.getSaldoFinal(), pixXBanco(r), r.getImportadoEm())).toList();
        List<SituacaoCim.Log> log = logRepository.findByMesReferenciaBetweenOrderByRegistradoEmDescIdDesc(inicio, fim)
                .stream().map(g -> new SituacaoCim.Log(YearMonth.from(g.getMesReferencia()).toString(), g.getCodigo(),
                        g.isOk(), g.getMensagem(), g.getRegistradoEm())).toList();
        return new SituacaoCim(meses, log);
    }

    private void log(LocalDate mes, RegistroCim registro, String codigo, boolean ok, String mensagem) {
        logRepository.save(new LogConciliacaoCim(mes, registro, codigo, ok, mensagem));
    }

    private Conta conta(String codigo) {
        return contaRepository.findByCodigo(codigo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta " + codigo + " não cadastrada"));
    }
}
