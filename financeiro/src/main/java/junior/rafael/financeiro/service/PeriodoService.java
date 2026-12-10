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
import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Fechamento mensal (Manual 5.3.1, etapa 4, e 5.4, item 3). Os meses fecham em ordem a partir de jan/2027 e
 * reabrem do último para trás, sempre com justificativa. Fechar exige a transitória da folha (1.1.3.01) zerada.
 */
@Service
@RequiredArgsConstructor
public class PeriodoService {

    static final String CONTA_TRANSITORIA = "1.1.3.01";
    private static final YearMonth PRIMEIRO_MES = YearMonth.from(ContratoService.DATA_CARGA);

    private final PeriodoFechadoRepository periodoRepository;
    private final HistoricoPeriodoRepository historicoRepository;
    private final ContaService contaService;

    @Transactional(readOnly = true)
    public boolean estaFechado(LocalDate data) {
        return periodoRepository.existsByCompetencia(data.withDayOfMonth(1));
    }

    @Transactional
    public void fechar(YearMonth mes) {
        LocalDate competencia = mes.atDay(1);
        if (periodoRepository.existsByCompetencia(competencia)) {
            throw new RegraContabilException("PERIODO_JA_FECHADO", "O mês " + rotulo(mes) + " já está fechado");
        }
        if (!mes.equals(PRIMEIRO_MES) && !periodoRepository.existsByCompetencia(mes.minusMonths(1).atDay(1))) {
            throw new RegraContabilException("FECHAMENTO_FORA_DE_ORDEM", "Feche antes o mês " + rotulo(mes.minusMonths(1))
                    + (mes.isBefore(PRIMEIRO_MES) ? " — a escrituração começa em " + rotulo(PRIMEIRO_MES) : ""));
        }
        BigDecimal transitoria = contaService.saldo(CONTA_TRANSITORIA, mes.atEndOfMonth());
        if (transitoria.signum() != 0) {
            throw new RegraContabilException("TRANSITORIA_COM_SALDO", "A conta transitória da folha (1.1.3.01) termina "
                    + rotulo(mes) + " com saldo " + transitoria + "; repasse a folha antes de fechar o mês");
        }
        periodoRepository.save(new PeriodoFechado(competencia));
        historicoRepository.save(new HistoricoPeriodo(competencia, Acao.FECHAMENTO, null));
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

    private static String rotulo(YearMonth mes) {
        return String.format("%02d/%d", mes.getMonthValue(), mes.getYear());
    }
}
