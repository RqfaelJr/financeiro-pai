package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.request.FiltroLancamentos;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.DcoResponse;
import junior.rafael.financeiro.response.DcoResponse.Categoria;
import junior.rafael.financeiro.response.DcoResponse.Destinacao;
import junior.rafael.financeiro.response.DcoResponse.Kpis;
import junior.rafael.financeiro.response.DcoResponse.LancamentoDco;
import junior.rafael.financeiro.response.DcoResponse.PontoYtd;
import junior.rafael.financeiro.response.PrevistoRealizadoLinha;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * DCO nativo (MGS v1.9, 4.3.2): lê o orçamento e o realizado do próprio SCF (Previsto × Realizado, com as regras do
 * BO), os compromissos contratuais e os saldos por destinação. Sem CSV nem localStorage do protótipo; o FCCP não entra
 * (Princípio da Entidade). Despesa orçamentária = classe 3, parcelas de dívida (2.1/2.2) e aportes (1.2), como no BO.
 * Comprometido = parcela contratual do mês ainda não paga, no mês corrente e nos futuros.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DcoService {

    private static final BigDecimal CEM = BigDecimal.valueOf(100);
    private static final int MAIORES = 10;

    private final PrevistoRealizadoService previstoRealizadoService;
    private final RelatorioService relatorioService;
    private final LancamentoService lancamentoService;
    private final PeriodoService periodoService;
    private final ContaRepository contaRepository;
    private final Clock relogio;

    /** natureza: TODAS, FIXAS ou VARIAVEIS; titular nulo = consolidado. */
    public DcoResponse painel(YearMonth mes, Titularidade titular, String natureza) {
        String filtro = natureza == null ? "TODAS" : natureza.toUpperCase();
        LocalDate hoje = LocalDate.now(relogio);
        YearMonth atual = YearMonth.from(hoje);
        BigDecimal ritmo = mes.equals(atual)
                ? BigDecimal.valueOf(hoje.getDayOfMonth() * 100.0 / mes.lengthOfMonth()).setScale(1, RoundingMode.HALF_EVEN)
                : mes.isBefore(atual) ? CEM.setScale(1) : BigDecimal.ZERO.setScale(1);

        Map<String, Conta> contas = contaRepository.findAllByOrderByCodigo().stream()
                .collect(Collectors.toMap(Conta::getCodigo, Function.identity()));
        List<PrevistoRealizadoLinha> linhas = previstoRealizadoService.porContaEMes(mes.getYear(), titular);
        Function<PrevistoRealizadoLinha, String> naturezaDa = l -> {
            Conta c = contas.get(l.codigoConta());
            return c != null && c.isGastoVariavel() ? "Variável" : "Fixa";
        };
        java.util.function.Predicate<PrevistoRealizadoLinha> passaNatureza = l -> switch (filtro) {
            case "FIXAS" -> naturezaDa.apply(l).equals("Fixa");
            case "VARIAVEIS" -> naturezaDa.apply(l).equals("Variável");
            default -> true;
        };
        boolean compromete = !mes.isBefore(atual);

        List<Categoria> categorias = new ArrayList<>();
        BigDecimal receitaOrcada = BigDecimal.ZERO;
        BigDecimal receitaRealizada = BigDecimal.ZERO;
        for (PrevistoRealizadoLinha l : linhas) {
            if (l.mes() != mes.getMonthValue() || !passaNatureza.test(l)) {
                continue;
            }
            if (l.codigoConta().startsWith("4.")) {
                receitaOrcada = receitaOrcada.add(l.previsto());
                receitaRealizada = receitaRealizada.add(l.realizado());
            } else if (ehDespesa(l.codigoConta()) && (l.previsto().signum() != 0 || l.realizado().signum() != 0)) {
                BigDecimal comprometido = compromete && contratual(l.codigoConta())
                        ? l.previsto().subtract(l.realizado()).max(BigDecimal.ZERO) : BigDecimal.ZERO;
                categorias.add(categoria(l, naturezaDa.apply(l), comprometido, ritmo));
            }
        }

        BigDecimal despesaOrcada = soma(categorias, Categoria::orcado);
        BigDecimal despesaRealizada = soma(categorias, Categoria::realizado);
        BigDecimal comprometido = soma(categorias, Categoria::comprometido);
        List<Destinacao> ddr = ddr(mes, titular, hoje);
        BigDecimal caixaLivre = ddr.get(0).saldo();
        List<LancamentoDco> doMes = lancamentosDoMes(mes, titular);
        List<LancamentoDco> pendentes = doMes.stream().filter(l -> l.conciliavel() && !l.conciliado()).toList();

        Kpis kpis = new Kpis(despesaOrcada, despesaRealizada, comprometido,
                despesaOrcada.subtract(despesaRealizada).subtract(comprometido),
                percentual(despesaRealizada.add(comprometido), despesaOrcada), receitaOrcada, receitaRealizada,
                percentual(receitaRealizada, receitaOrcada), receitaRealizada.subtract(despesaRealizada), caixaLivre,
                caixaLivre.subtract(comprometido), pendentes.size(), soma(pendentes, LancamentoDco::valor));

        List<LancamentoDco> maiores = doMes.stream()
                .sorted(Comparator.comparing(LancamentoDco::valor).reversed()).limit(MAIORES).toList();
        categorias.sort(Comparator.comparing(Categoria::codigoConta));
        return new DcoResponse(mes.toString(), titular == null ? "CONSOLIDADO" : titular.name(), filtro, ritmo, kpis,
                categorias, ytd(linhas, mes, passaNatureza), ddr, maiores);
    }

    private static Categoria categoria(PrevistoRealizadoLinha l, String natureza, BigDecimal comprometido, BigDecimal ritmo) {
        BigDecimal executado = l.realizado().add(comprometido);
        if (l.previsto().signum() <= 0) {
            // Gasto sem dotação no mês: estouro por definição
            return new Categoria(l.codigoConta(), l.tituloConta(), natureza, l.previsto(), l.realizado(), comprometido,
                    null, executado.signum() > 0 ? "VERMELHO" : "VERDE", executado.signum() > 0 ? "Sem dotação" : "Normal");
        }
        BigDecimal pct = percentual(executado, l.previsto());
        String[] semaforo = semaforo(pct, ritmo, natureza);
        return new Categoria(l.codigoConta(), l.tituloConta(), natureza, l.previsto(), l.realizado(), comprometido, pct,
                semaforo[0], semaforo[1]);
    }

    /**
     * Precedência Vermelho > Amarelo > Verde (MGS 4.3.2); acima de 100% o rótulo é "Estourada". Despesa fixa até o
     * orçado (≤ 100%) cumpriu a meta e fica verde: vermelho só quando passa do orçado (decisão de 26/12/2026).
     */
    public static String[] semaforo(BigDecimal pct, BigDecimal ritmo, String natureza) {
        if (pct.compareTo(CEM) > 0) return new String[]{"VERMELHO", "Estourada"};
        if (!"Variável".equals(natureza)) return new String[]{"VERDE", "Normal"};
        if (pct.compareTo(BigDecimal.valueOf(90)) > 0) return new String[]{"VERMELHO", "Crítico"};
        if (pct.compareTo(BigDecimal.valueOf(75)) > 0
                || ("Variável".equals(natureza) && pct.compareTo(ritmo.add(BigDecimal.valueOf(15))) > 0)) {
            return new String[]{"AMARELO", "Alerta"};
        }
        return new String[]{"VERDE", "Normal"};
    }

    private static List<PontoYtd> ytd(List<PrevistoRealizadoLinha> linhas,
                                      YearMonth mes, java.util.function.Predicate<PrevistoRealizadoLinha> passaNatureza) {
        Map<Integer, BigDecimal[]> porMes = new TreeMap<>();
        for (int m = 1; m <= mes.getMonthValue(); m++) {
            porMes.put(m, new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
        }
        for (PrevistoRealizadoLinha l : linhas) {
            BigDecimal[] v = porMes.get(l.mes());
            if (v == null || !passaNatureza.test(l)) {
                continue;
            }
            if (l.codigoConta().startsWith("4.")) {
                v[0] = v[0].add(l.realizado());
            } else if (ehDespesa(l.codigoConta())) {
                v[1] = v[1].add(l.realizado());
            }
        }
        List<PontoYtd> pontos = new ArrayList<>();
        BigDecimal receita = BigDecimal.ZERO;
        BigDecimal despesa = BigDecimal.ZERO;
        for (Map.Entry<Integer, BigDecimal[]> e : porMes.entrySet()) {
            receita = receita.add(e.getValue()[0]);
            despesa = despesa.add(e.getValue()[1]);
            pontos.add(new PontoYtd(YearMonth.of(mes.getYear(), e.getKey()).toString(), receita, despesa,
                    receita.subtract(despesa)));
        }
        return pontos;
    }

    /** Caixa Livre (1.1.1), Vale Alimentação (1.1.2) e Recursos de Terceiros (1.1.5), pelo BP do titular. */
    private List<Destinacao> ddr(YearMonth mes, Titularidade titular, LocalDate hoje) {
        LocalDate data = YearMonth.from(hoje).equals(mes) ? hoje : mes.atEndOfMonth();
        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(data, titular);
        Function<String, BigDecimal> saldo = codigo -> bp.ativo().stream().filter(l -> l.codigo().equals(codigo))
                .map(BalancoPatrimonialResponse.LinhaBalanco::valor).findFirst().orElse(BigDecimal.ZERO);
        return List.of(new Destinacao("Caixa Livre", "1.1.1", saldo.apply("1.1.1"), false),
                new Destinacao("Vale Alimentação", "1.1.2", saldo.apply("1.1.2"), true),
                new Destinacao("Recursos de Terceiros", "1.1.5", saldo.apply("1.1.5"), true));
    }

    private List<LancamentoDco> lancamentosDoMes(YearMonth mes, Titularidade titular) {
        boolean aberto = !periodoService.estaFechado(mes.atDay(1));
        return lancamentoService.listar(new FiltroLancamentos(mes.atDay(1), mes.atEndOfMonth(), titular, null, null, null))
                .stream().filter(l -> l.getOrigem() != OrigemLancamento.ABERTURA)
                .map(l -> lancamentoDco(l, aberto)).toList();
    }

    private static LancamentoDco lancamentoDco(Lancamento l, boolean mesAberto) {
        boolean receita = l.getPartidas().stream().anyMatch(p -> p.getNatureza() == Natureza.C
                && p.getConta().getCodigo().startsWith("4."));
        boolean despesa = l.getPartidas().stream().anyMatch(p -> p.getNatureza() == Natureza.D
                && (ehDespesa(p.getConta().getCodigo())));
        // Conta que dá nome à linha: a de resultado/orçamento, senão a primeira fora do banco
        Partida principal = l.getPartidas().stream()
                .filter(p -> p.getConta().getCodigo().startsWith("4.") || ehDespesa(p.getConta().getCodigo()))
                .findFirst().orElse(l.getPartidas().stream()
                        .filter(p -> !p.getConta().getCodigo().startsWith("1.1.1.")).findFirst()
                        .orElse(l.getPartidas().get(0)));
        boolean noBanco = l.getPartidas().stream().anyMatch(p -> p.getConta().getCodigo().startsWith("1.1.1."));
        return new LancamentoDco(l.getId(), l.getData(), l.getHistorico(), principal.getConta().getCodigo(),
                principal.getConta().getTitulo(), l.getTitularidade().name(), l.getOrigem().name(),
                receita ? "RECEITA" : despesa ? "DESPESA" : "MOVIMENTACAO", l.totalDebitos(), l.getConciliadoEm() != null,
                noBanco && mesAberto);
    }

    private static boolean ehDespesa(String codigo) {
        return codigo.startsWith("3.") || contratual(codigo) || codigo.startsWith("1.2.");
    }

    /** Parcela de dívida com contrato (2.1/2.2, sem os valores de terceiros 2.1.4). */
    private static boolean contratual(String codigo) {
        return (codigo.startsWith("2.1.") || codigo.startsWith("2.2.")) && !codigo.startsWith("2.1.4.");
    }

    private static BigDecimal percentual(BigDecimal parte, BigDecimal total) {
        return total.signum() == 0 ? BigDecimal.ZERO.setScale(1)
                : parte.multiply(CEM).divide(total, 1, RoundingMode.HALF_EVEN);
    }

    private static <T> BigDecimal soma(List<T> itens, Function<T, BigDecimal> valor) {
        return itens.stream().map(valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
