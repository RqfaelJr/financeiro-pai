package junior.rafael.financeiro.exportacao;

import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exportacao.PacoteAuditoria.LinhaDiario;
import junior.rafael.financeiro.exportacao.PacoteAuditoria.Validacao;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.BalanceteResponse;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.BfResponse;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.response.DfcResponse;
import junior.rafael.financeiro.service.BalancoFinanceiroService;
import junior.rafael.financeiro.service.BalancoOrcamentarioService;
import junior.rafael.financeiro.service.DemonstracaoFluxosCaixaService;
import junior.rafael.financeiro.service.PrevistoRealizadoService;
import junior.rafael.financeiro.service.ProjecaoTrienalService;
import junior.rafael.financeiro.service.RelatorioService;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/**
 * Pacote de auditoria do exercício (Manual 5.4, item 6.b): os demonstrativos dos endpoints existentes, no ano inteiro,
 * com os selos de validação, o diário e o previsto × realizado por conta e mês.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PacoteAuditoriaService {

    private final RelatorioService relatorioService;
    private final BalancoOrcamentarioService boService;
    private final BalancoFinanceiroService bfService;
    private final DemonstracaoFluxosCaixaService dfcService;
    private final ProjecaoTrienalService projecaoService;
    private final PrevistoRealizadoService previstoRealizadoService;
    private final PartidaRepository partidaRepository;

    /** Titular nulo = consolidado. */
    public PacoteAuditoria pacote(int exercicio, Titularidade titular) {
        LocalDate inicio = LocalDate.of(exercicio, 1, 1);
        LocalDate fim = LocalDate.of(exercicio, 12, 31);
        BalanceteResponse balancete = relatorioService.balancete(inicio, fim, titular);
        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(fim, titular);
        BoResponse bo = boService.bo(Periodicidade.ANO, exercicio, null, titular);
        BfResponse bf = bfService.bf(Periodicidade.ANO, exercicio, null, titular);
        DfcResponse dfc = dfcService.dfc(Periodicidade.ANO, exercicio, null, titular);
        List<Validacao> validacoes = List.of(
                new Validacao("balancete", "Débitos = Créditos", balancete.equilibrado()),
                new Validacao("bp", "EQUILIBRADO", bp.equilibrado()),
                new Validacao("bo", "BALANCEADO", bo.balanceado()),
                new Validacao("bf", "EQUILIBRADO", bf.equilibrado()),
                new Validacao("dfc", "CONCILIADO", dfc.conciliado()));

        return new PacoteAuditoria(exercicio, titular, LocalDateTime.now(), inicio, fim, validacoes, balancete, bp,
                relatorioService.dre(Periodicidade.ANO, exercicio, null, titular), bo, bf, dfc,
                diario(inicio, fim, titular), previstoRealizadoService.porContaEMes(exercicio, titular),
                projecaoService.projetar(exercicio, titular));
    }

    /** Uma linha por partida, por data, lançamento e partida. */
    private List<LinhaDiario> diario(LocalDate inicio, LocalDate fim, Titularidade titular) {
        List<Titularidade> titulares = titular == null ? Arrays.asList(Titularidade.values()) : List.of(titular);
        return partidaRepository.doPeriodo(inicio, fim, titulares).stream()
                .sorted(Comparator.comparing((Partida p) -> p.getLancamento().getData())
                        .thenComparing(p -> p.getLancamento().getId()).thenComparing(Partida::getId))
                .map(p -> {
                    Lancamento l = p.getLancamento();
                    return new LinhaDiario(l.getId(), l.getData(), l.getHistorico(), l.getTitularidade(), l.getOrigem(),
                            l.getEstornoDe() == null ? null : l.getEstornoDe().getId(), p.getConta().getCodigo(),
                            p.getConta().getTitulo(), p.getNatureza(), p.getValor(),
                            p.getContrato() == null ? null : p.getContrato().getId());
                })
                .toList();
    }
}
