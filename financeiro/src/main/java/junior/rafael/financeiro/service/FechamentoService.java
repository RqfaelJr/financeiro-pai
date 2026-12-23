package junior.rafael.financeiro.service;

import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.ImportacaoCimResultado;
import junior.rafael.financeiro.importacao.ImportacaoCimService;
import junior.rafael.financeiro.request.FechamentoRequest;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.response.DreResponse;
import junior.rafael.financeiro.response.PreValidacaoFechamentoResponse;
import junior.rafael.financeiro.response.PreValidacaoFechamentoResponse.Resumo;
import junior.rafael.financeiro.response.PreValidacaoFechamentoResponse.Verificacao;
import junior.rafael.financeiro.response.PrevistoRealizadoLinha;
import junior.rafael.financeiro.response.TetoVariavelResponse;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Modal de Fechamento (Manual 5.3.1, etapa 4: conciliação com o extrato, transitória zerada e BF == DFC), com a trava
 * de data do PeriodoService:
 * pré-validação do mês, conciliação declarada e fechamento com protocolo de auditoria.
 */
@Service
@RequiredArgsConstructor
public class FechamentoService {


    private final PeriodoService periodoService;
    private final RelatorioService relatorioService;
    private final BalancoOrcamentarioService boService;
    private final BalancoFinanceiroService bfService;
    private final DemonstracaoFluxosCaixaService dfcService;
    private final OrcamentoService orcamentoService;
    private final PrevistoRealizadoService previstoRealizadoService;
    private final ImportacaoCimService cimService;

    @Transactional(readOnly = true)
    public PreValidacaoFechamentoResponse preValidacao(YearMonth mes) {
        LocalDate inicio = mes.atDay(1);
        LocalDate fim = mes.atEndOfMonth();
        int ano = mes.getYear();
        int m = mes.getMonthValue();

        List<Verificacao> bloqueios = new ArrayList<>();
        RegraContabilException ordem = periodoService.impedimentoDeOrdem(mes);
        bloqueios.add(new Verificacao("ORDEM", "Mês é o próximo a fechar", ordem == null,
                ordem == null ? null : ordem.getMessage()));
        RegraContabilException emAndamento = periodoService.impedimentoDeData(mes);
        bloqueios.add(new Verificacao("DATA", "Mês encerrado (hoje ≥ último dia do mês)", emAndamento == null,
                emAndamento != null ? emAndamento.getMessage()
                        : periodoService.modoEnsaio() ? "Trava de data desligada: modo ensaio (SCF_ENSAIO)" : null));
        BigDecimal transitoria = periodoService.saldoTransitoria(mes);
        bloqueios.add(new Verificacao("TRANSITORIA", "Transitória da folha (1.1.3.01) zerada", transitoria.signum() == 0,
                transitoria.signum() == 0 ? null : "Saldo de R$ " + transitoria + " no fim do mês; repasse a folha"));
        bloqueios.add(new Verificacao("BALANCETE", "Balancete: débitos = créditos",
                relatorioService.balancete(inicio, fim, null).equilibrado(), null));
        bloqueios.add(new Verificacao("BP", "Balanço Patrimonial EQUILIBRADO",
                relatorioService.balancoPatrimonial(fim, null).equilibrado(), null));
        BoResponse bo = boService.bo(Periodicidade.MES, ano, m, null);
        bloqueios.add(new Verificacao("BO", "Balanço Orçamentário BALANCEADO", bo.balanceado(), null));
        bloqueios.add(new Verificacao("BF", "Balanço Financeiro EQUILIBRADO",
                bfService.bf(Periodicidade.MES, ano, m, null).equilibrado(), null));
        bloqueios.add(new Verificacao("DFC", "DFC CONCILIADA com o caixa do BF",
                dfcService.dfc(Periodicidade.MES, ano, m, null).conciliado(), null));

        List<Verificacao> alertas = new ArrayList<>();
        List<PrevistoRealizadoLinha> semSalario = previstoRealizadoService.porContaEMes(ano, null).stream()
                .filter(l -> l.mes() == m && l.codigoConta().startsWith("4.1.")
                        && l.previsto().signum() > 0 && l.realizado().signum() == 0)
                .toList();
        alertas.add(new Verificacao("SALARIO", "Salários previstos lançados", semSalario.isEmpty(), semSalario.isEmpty()
                ? null : "Sem lançamento no mês: " + semSalario.stream()
                .map(l -> l.codigoConta() + " " + l.tituloConta()).collect(Collectors.joining("; "))));
        TetoVariavelResponse.Periodo teto = orcamentoService.tetoVariavel(fim).mes();
        // Sem teto orçado no mês (SEM_TETO) não há o que estourar
        boolean dentroDoTeto = teto.teto().signum() == 0 || teto.consumido().compareTo(teto.teto()) <= 0;
        alertas.add(new Verificacao("TETO_VARIAVEL", "Gastos variáveis dentro do teto (Norma 3)", dentroDoTeto,
                dentroDoTeto ? null : "Consumido R$ " + teto.consumido() + " de um teto de R$ " + teto.teto()));
        ImportacaoCimResultado.Conferencia cim = cimService.conferenciaDoMes(mes);
        alertas.add(new Verificacao("CIM", "PIX do CIM (FCCP) bate com 1.1.1.01", cim.ok(), cim.ok() ? null : cim.mensagem()));

        DreResponse dre = relatorioService.dre(Periodicidade.MES, ano, m, null);
        BigDecimal parcelas = bo.despesas().stream().filter(l -> l.referencia().equals("4.1"))
                .map(BoResponse.LinhaDespesa::paga).findFirst().orElse(BigDecimal.ZERO);
        PeriodoService.Snapshot s = periodoService.snapshot(mes);
        Resumo resumo = new Resumo(s.saldoBanco(), s.saldoVa(), s.passivoTotal(), transitoria, dre.totalReceitas(),
                dre.totalDespesas(), dre.resultado(), s.totalLancamentos(), parcelas, teto.teto(), teto.consumido());

        boolean podeFechar = bloqueios.stream().allMatch(Verificacao::ok);
        return new PreValidacaoFechamentoResponse(mes.toString(), podeFechar, bloqueios, alertas, resumo);
    }

    /** Fecha o mês depois da conciliação declarada e da pré-validação sem bloqueios; devolve o protocolo. */
    @Transactional
    public String fechar(YearMonth mes, FechamentoRequest request) {
        if (request == null || !request.saldoBancoConferido() || !request.parcelasConferidas()) {
            throw new RegraContabilException("CONCILIACAO_OBRIGATORIA", "Confirme a conferência do saldo da 1.1.1.01 "
                    + "com o extrato do BB e das parcelas e faturas antes de fechar " + PeriodoService.rotulo(mes));
        }
        // Ordem, data e transitória mantêm os códigos de erro próprios do PeriodoService
        RegraContabilException ordem = periodoService.impedimentoDeOrdem(mes);
        if (ordem != null) {
            throw ordem;
        }
        List<Verificacao> falhas = preValidacao(mes).bloqueios().stream()
                .filter(v -> !v.ok() && !v.codigo().equals("TRANSITORIA") && !v.codigo().equals("DATA")).toList();
        if (!falhas.isEmpty()) {
            throw new RegraContabilException("FECHAMENTO_BLOQUEADO", "Não é possível fechar " + PeriodoService.rotulo(mes)
                    + ": " + falhas.stream().map(Verificacao::descricao).collect(Collectors.joining("; ")) + " — falhou");
        }
        return periodoService.fechar(mes);
    }
}
