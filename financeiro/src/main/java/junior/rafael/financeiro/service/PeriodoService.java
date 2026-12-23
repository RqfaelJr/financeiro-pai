package junior.rafael.financeiro.service;

import junior.rafael.financeiro.configuration.ModoEnsaio;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.periodo.HistoricoPeriodo;
import junior.rafael.financeiro.domain.periodo.HistoricoPeriodo.Acao;
import junior.rafael.financeiro.domain.periodo.PeriodoFechado;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.HistoricoPeriodoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.repository.PeriodoFechadoRepository;
import junior.rafael.financeiro.response.PeriodosResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.time.format.DateTimeFormatter;
import java.time.YearMonth;

/**
 * Fechamento mensal (Manual 5.3.1, etapa 4, e 5.4, item 3). Os meses fecham em ordem a partir de jan/2027 e
 * reabrem do último para trás, sempre com justificativa (mínimo de 15 caracteres; o protocolo reaberto fica no
 * histórico). Fechar exige o mês encerrado (hoje ≥ último dia; o modo ensaio desliga essa trava) e a transitória da
 * folha (1.1.3.01) zerada, e gera um protocolo de auditoria novo a cada fechamento. A pré-validação completa e a conciliação ficam no FechamentoService.
 */
@Service
@RequiredArgsConstructor
public class PeriodoService {

    static final String CONTA_TRANSITORIA = "1.1.3.01";
    static final String CONTA_BANCO = "1.1.1.01";
    static final String CONTA_VA = "1.1.2.01";
    private static final YearMonth PRIMEIRO_MES = YearMonth.from(ContratoService.DATA_CARGA);
    static final int JUSTIFICATIVA_MINIMA = 15;

    private final PeriodoFechadoRepository periodoRepository;
    private final HistoricoPeriodoRepository historicoRepository;
    private final ContaService contaService;
    private final LancamentoRepository lancamentoRepository;
    private final PartidaRepository partidaRepository;
    private final Clock relogio;
    private final ModoEnsaio modoEnsaio;

    @Transactional(readOnly = true)
    public boolean estaFechado(LocalDate data) {
        return periodoRepository.existsByCompetencia(data.withDayOfMonth(1));
    }

    /** Fecha o mês e devolve o protocolo de auditoria gravado no histórico. */
    @Transactional
    public String fechar(YearMonth mes) {
        RegraContabilException impedimento = impedimentoDeOrdem(mes);
        if (impedimento != null) {
            throw impedimento;
        }
        RegraContabilException emAndamento = impedimentoDeData(mes);
        if (emAndamento != null) {
            throw emAndamento;
        }
        BigDecimal transitoria = saldoTransitoria(mes);
        if (transitoria.signum() != 0) {
            throw new RegraContabilException("TRANSITORIA_COM_SALDO", "A conta transitória da folha (1.1.3.01) termina "
                    + rotulo(mes) + " com saldo " + transitoria + "; repasse a folha antes de fechar o mês");
        }
        LocalDate competencia = mes.atDay(1);
        String protocolo = novoProtocolo(mes);
        periodoRepository.save(new PeriodoFechado(competencia));
        historicoRepository.save(new HistoricoPeriodo(competencia, Acao.FECHAMENTO, null, protocolo));
        return protocolo;
    }

    /** Mês já fechado ou anterior ainda aberto; nulo quando o mês pode ser o próximo a fechar. */
    @Transactional(readOnly = true)
    public RegraContabilException impedimentoDeOrdem(YearMonth mes) {
        if (periodoRepository.existsByCompetencia(mes.atDay(1))) {
            return new RegraContabilException("PERIODO_JA_FECHADO", "O mês " + rotulo(mes) + " já está fechado");
        }
        if (!mes.equals(PRIMEIRO_MES) && !periodoRepository.existsByCompetencia(mes.minusMonths(1).atDay(1))) {
            return new RegraContabilException("FECHAMENTO_FORA_DE_ORDEM", "Feche antes o mês " + rotulo(mes.minusMonths(1))
                    + (mes.isBefore(PRIMEIRO_MES) ? " — a escrituração começa em " + rotulo(PRIMEIRO_MES) : ""));
        }
        return null;
    }

    /** Mês ainda em andamento (hoje antes do último dia); nulo quando já pode fechar ou no modo ensaio. */
    public RegraContabilException impedimentoDeData(YearMonth mes) {
        LocalDate ultimoDia = mes.atEndOfMonth();
        if (modoEnsaio.ativo() || !LocalDate.now(relogio).isBefore(ultimoDia)) {
            return null;
        }
        return new RegraContabilException("MES_EM_ANDAMENTO", "O mês " + rotulo(mes) + " ainda está em andamento; o fechamento "
                + "libera em " + ultimoDia.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
    }

    public boolean modoEnsaio() {
        return modoEnsaio.ativo();
    }

    @Transactional(readOnly = true)
    public BigDecimal saldoTransitoria(YearMonth mes) {
        return contaService.saldo(CONTA_TRANSITORIA, mes.atEndOfMonth());
    }

    /** Retrato do mês no último dia: entra no resumo do Modal de Fechamento e no hash do protocolo. */
    public record Snapshot(BigDecimal saldoBanco, BigDecimal saldoVa, BigDecimal passivoTotal, BigDecimal somaDebitos,
                           long totalLancamentos) {
    }

    @Transactional(readOnly = true)
    public Snapshot snapshot(YearMonth mes) {
        LocalDate inicio = mes.atDay(1);
        LocalDate fim = mes.atEndOfMonth();
        return new Snapshot(contaService.saldo(CONTA_BANCO, fim), contaService.saldo(CONTA_VA, fim),
                contaService.saldo("2.1", fim).add(contaService.saldo("2.2", fim)),
                partidaRepository.somaDebitos(inicio, fim, Natureza.D), lancamentoRepository.countByDataBetween(inicio, fim));
    }

    /**
     * SCF-AAAA-MM-XXXXXX (MGS v1.9, 4.2, camada 4): XXXXXX = início do SHA-256 de ano/mês + timestamp + soma dos débitos
     * + saldo final do banco + passivo total + nº de lançamentos. Colisão (raríssima) acrescenta um contador ao insumo.
     */
    private String novoProtocolo(YearMonth mes) {
        Snapshot s = snapshot(mes);
        String insumo = mes + "|" + LocalDateTime.now(relogio) + "|" + s.somaDebitos().toPlainString() + "|"
                + s.saldoBanco().toPlainString() + "|" + s.passivoTotal().toPlainString() + "|" + s.totalLancamentos();
        for (int tentativa = 0; ; tentativa++) {
            String protocolo = String.format("SCF-%d-%02d-%s", mes.getYear(), mes.getMonthValue(),
                    sha256(tentativa == 0 ? insumo : insumo + "|" + tentativa).substring(0, 6).toUpperCase());
            if (!historicoRepository.existsByProtocolo(protocolo)) {
                return protocolo;
            }
        }
    }

    private static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    @Transactional
    public void reabrir(YearMonth mes, String justificativa) {
        if (justificativa == null || justificativa.isBlank()) {
            throw new RegraContabilException("JUSTIFICATIVA_OBRIGATORIA", "Informe a justificativa da reabertura");
        }
        if (justificativa.trim().length() < JUSTIFICATIVA_MINIMA) {
            throw new RegraContabilException("JUSTIFICATIVA_CURTA", "Descreva o motivo da reabertura com pelo menos "
                    + JUSTIFICATIVA_MINIMA + " caracteres");
        }
        LocalDate competencia = mes.atDay(1);
        PeriodoFechado periodo = periodoRepository.findByCompetencia(competencia)
                .orElseThrow(() -> new RegraContabilException("PERIODO_ABERTO", "O mês " + rotulo(mes) + " não está fechado"));
        if (periodoRepository.existsByCompetenciaAfter(competencia)) {
            throw new RegraContabilException("REABERTURA_FORA_DE_ORDEM",
                    "Reabra antes os meses fechados depois de " + rotulo(mes));
        }
        // O fechamento reaberto continua no histórico; a reabertura aponta o protocolo dele
        String protocoloReaberto = historicoRepository
                .findFirstByCompetenciaAndAcaoOrderByRegistradoEmDescIdDesc(competencia, Acao.FECHAMENTO)
                .map(HistoricoPeriodo::getProtocolo).orElse(null);
        periodoRepository.delete(periodo);
        historicoRepository.save(HistoricoPeriodo.reabertura(competencia, justificativa.trim(), protocoloReaberto));
    }

    @Transactional(readOnly = true)
    public PeriodosResponse listar() {
        return new PeriodosResponse(
                periodoRepository.findAllByOrderByCompetencia().stream()
                        .map(p -> YearMonth.from(p.getCompetencia()).toString()).toList(),
                historicoRepository.findAllByOrderByRegistradoEmDescIdDesc().stream()
                        .map(PeriodosResponse.Evento::of).toList());
    }

    static String rotulo(YearMonth mes) {
        return String.format("%02d/%d", mes.getMonthValue(), mes.getYear());
    }
}
