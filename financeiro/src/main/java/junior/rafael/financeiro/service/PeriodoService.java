package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.periodo.HistoricoPeriodo;
import junior.rafael.financeiro.domain.periodo.HistoricoPeriodo.Acao;
import junior.rafael.financeiro.domain.periodo.PeriodoFechado;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.HistoricoPeriodoRepository;
import junior.rafael.financeiro.repository.PeriodoFechadoRepository;
import junior.rafael.financeiro.response.PeriodosResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Fechamento mensal (Manual 5.3.1, etapa 4, e 5.4, item 3). Os meses fecham em ordem a partir de jan/2027 e
 * reabrem do último para trás, sempre com justificativa. Fechar exige a transitória da folha (1.1.3.01) zerada e gera
 * o protocolo de auditoria do fechamento. A pré-validação completa e a conciliação ficam no FechamentoService.
 */
@Service
@RequiredArgsConstructor
public class PeriodoService {

    static final String CONTA_TRANSITORIA = "1.1.3.01";
    private static final YearMonth PRIMEIRO_MES = YearMonth.from(ContratoService.DATA_CARGA);
    /** Sem 0/O e 1/I/L, para o protocolo ser lido e digitado sem ambiguidade. */
    private static final String ALFABETO_PROTOCOLO = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    private static final SecureRandom ALEATORIO = new SecureRandom();

    private final PeriodoFechadoRepository periodoRepository;
    private final HistoricoPeriodoRepository historicoRepository;
    private final ContaService contaService;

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

    @Transactional(readOnly = true)
    public BigDecimal saldoTransitoria(YearMonth mes) {
        return contaService.saldo(CONTA_TRANSITORIA, mes.atEndOfMonth());
    }

    /** SCF-AAAA-MM-XXXXXX, único no histórico. */
    private String novoProtocolo(YearMonth mes) {
        String protocolo;
        do {
            StringBuilder sufixo = new StringBuilder();
            for (int i = 0; i < 6; i++) {
                sufixo.append(ALFABETO_PROTOCOLO.charAt(ALEATORIO.nextInt(ALFABETO_PROTOCOLO.length())));
            }
            protocolo = String.format("SCF-%d-%02d-%s", mes.getYear(), mes.getMonthValue(), sufixo);
        } while (historicoRepository.existsByProtocolo(protocolo));
        return protocolo;
    }

    @Transactional
    public void reabrir(YearMonth mes, String justificativa) {
        if (justificativa == null || justificativa.isBlank()) {
            throw new RegraContabilException("JUSTIFICATIVA_OBRIGATORIA", "Informe a justificativa da reabertura");
        }
        LocalDate competencia = mes.atDay(1);
        PeriodoFechado periodo = periodoRepository.findByCompetencia(competencia)
                .orElseThrow(() -> new RegraContabilException("PERIODO_ABERTO", "O mês " + rotulo(mes) + " não está fechado"));
        if (periodoRepository.existsByCompetenciaAfter(competencia)) {
            throw new RegraContabilException("REABERTURA_FORA_DE_ORDEM",
                    "Reabra antes os meses fechados depois de " + rotulo(mes));
        }
        periodoRepository.delete(periodo);
        historicoRepository.save(new HistoricoPeriodo(competencia, Acao.REABERTURA, justificativa.trim()));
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
