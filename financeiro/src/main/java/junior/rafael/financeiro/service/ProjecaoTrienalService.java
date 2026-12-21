package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.domain.orcamento.PremissaProjecao;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.PremissaProjecaoRepository;
import junior.rafael.financeiro.request.PremissaProjecaoRequest;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.response.PremissaProjecaoResponse;
import junior.rafael.financeiro.response.ProjecaoTrienalResponse;
import junior.rafael.financeiro.response.ProjecaoTrienalResponse.LinhaProjecao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import static junior.rafael.financeiro.service.BalancoOrcamentarioService.razao;

/**
 * Projeção trienal AFO (Manual 2.1.2 e 5.4, item 4; aba 7_Projecao_Plurianual_AFO): premissas gravadas por
 * exercício-base; receitas e despesas do orçamento de T reajustadas ano a ano; parcelas pelo cronograma dos contratos
 * em cada ano, sem reajuste (o ano cheio e o fim do contrato saem do cronograma).
 */
@Service
@RequiredArgsConstructor
public class ProjecaoTrienalService {

    static final BigDecimal TAXA_PADRAO = new BigDecimal("0.045");
    private static final int ANOS = 3;
    /** Limites das colunas da premissa (numeric 7,4 e 15,2). */
    private static final BigDecimal TAXA_MAXIMA = BigDecimal.TEN;
    private static final BigDecimal AMORTIZACAO_MAXIMA = new BigDecimal("10000000000");
    private static final Set<GrupoOrcamentario> DESPESAS = Set.of(GrupoOrcamentario.DESPESA_FIXA_SAUDE,
            GrupoOrcamentario.APORTE_PREVIDENCIA, GrupoOrcamentario.GASTO_VARIAVEL);

    private final PremissaProjecaoRepository premissaRepository;
    private final OrcamentoService orcamentoService;

    @Transactional(readOnly = true)
    public PremissaProjecaoResponse premissas(int exercicio) {
        return premissaRepository.findByExercicio(exercicio)
                .map(p -> new PremissaProjecaoResponse(exercicio, p.getTaxaReceitas(), p.getTaxaDespesas(),
                        p.getAmortizacaoExtraAnual(), true))
                .orElseGet(() -> new PremissaProjecaoResponse(exercicio, TAXA_PADRAO, TAXA_PADRAO, BigDecimal.ZERO, false));
    }

    @Transactional
    public PremissaProjecaoResponse salvarPremissas(int exercicio, PremissaProjecaoRequest request) {
        validarTaxa(request.taxaReceitas(), "receitas");
        validarTaxa(request.taxaDespesas(), "despesas");
        if (request.amortizacaoExtraAnual() == null || request.amortizacaoExtraAnual().signum() < 0
                || request.amortizacaoExtraAnual().compareTo(AMORTIZACAO_MAXIMA) >= 0) {
            throw new RegraContabilException("PREMISSA_INVALIDA",
                    "A amortização extraordinária anual deve ficar entre R$ 0 e R$ 10.000.000.000");
        }
        PremissaProjecao p = premissaRepository.findByExercicio(exercicio).orElseGet(() -> new PremissaProjecao(exercicio));
        p.setTaxaReceitas(request.taxaReceitas());
        p.setTaxaDespesas(request.taxaDespesas());
        p.setAmortizacaoExtraAnual(request.amortizacaoExtraAnual());
        premissaRepository.save(p);
        return premissas(exercicio);
    }

    /** Titular nulo = consolidado. */
    @Transactional(readOnly = true)
    public ProjecaoTrienalResponse projetar(int exercicio, Titularidade titular) {
        PremissaProjecaoResponse premissas = premissas(exercicio);
        List<ItemOrcamentoResponse> itens = orcamentoService.grade(exercicio, titular).itens();

        List<LinhaProjecao> receitas = itens.stream().filter(i -> i.grupo().receita())
                .map(i -> reajustada(i, premissas.taxaReceitas())).toList();
        List<LinhaProjecao> despesas = itens.stream().filter(i -> DESPESAS.contains(i.grupo()))
                .map(i -> reajustada(i, premissas.taxaDespesas())).toList();
        List<LinhaProjecao> parcelas = parcelas(exercicio, titular);

        LinhaProjecao totalReceitas = total("TOTAL DE RECEITAS PROJETADAS (A)", receitas);
        LinhaProjecao totalDespesas = total("TOTAL DE DESPESAS FIXAS E CORRENTES PROJETADAS (B)", despesas);
        LinhaProjecao totalParcelas = total("TOTAL DE PARCELAS CONTRATUAIS DE DÍVIDAS (C)", parcelas);
        LinhaProjecao amortizacao = linha(null, "(−) Amortização extraordinária anual estimada (Avalanche)", null,
                valores(ano -> premissas.amortizacaoExtraAnual()));
        LinhaProjecao saidas = total("TOTAL DE SAÍDAS ORÇAMENTÁRIAS PROJETADAS (D = B + C)",
                List.of(totalDespesas, totalParcelas));
        LinhaProjecao resultado = linha(null, "(=) RESULTADO ORÇAMENTÁRIO ANUAL (A − D − amortização extra)", null,
                valores(ano -> totalReceitas.valores().get(ano).subtract(saidas.valores().get(ano))
                        .subtract(amortizacao.valores().get(ano))));
        LinhaProjecao necessidade = new LinhaProjecao(null, "(=) Necessidade média mensal de equilíbrio", null,
                valores(ano -> resultado.valores().get(ano).divide(BigDecimal.valueOf(12), 2, RoundingMode.HALF_EVEN)),
                resultado.acumulado().divide(BigDecimal.valueOf(36), 2, RoundingMode.HALF_EVEN));
        // Arrays.asList aceita as razões nulas (sem receita), que List.of recusaria
        LinhaProjecao comprometimento = new LinhaProjecao(null, "Comprometimento da receita com dívidas (C ÷ A)", null,
                Arrays.asList(IntStream.range(0, ANOS)
                        .mapToObj(ano -> razao(totalParcelas.valores().get(ano), totalReceitas.valores().get(ano)))
                        .toArray(BigDecimal[]::new)),
                razao(totalParcelas.acumulado(), totalReceitas.acumulado()));
        boolean semOrcamento = totalReceitas.valores().stream().allMatch(v -> v.signum() == 0)
                && saidas.valores().stream().allMatch(v -> v.signum() == 0);
        String diagnostico = semOrcamento ? "SEM ORÇAMENTO"
                : resultado.acumulado().signum() >= 0 ? "SUPERÁVIT TRIENAL" : "DÉFICIT ESTRUTURAL";

        return new ProjecaoTrienalResponse(exercicio, titular, premissas, List.of(exercicio, exercicio + 1, exercicio + 2),
                receitas, totalReceitas, despesas, totalDespesas, parcelas, totalParcelas, amortizacao, saidas, resultado,
                necessidade, comprometimento, diagnostico);
    }

    /** Item do orçamento de T reajustado a cada ano pela taxa, arredondado a 2 casas em cada ano. */
    private static LinhaProjecao reajustada(ItemOrcamentoResponse item, BigDecimal taxa) {
        BigDecimal fator = BigDecimal.ONE.add(taxa);
        List<BigDecimal> v = new ArrayList<>();
        v.add(item.total());
        for (int ano = 1; ano < ANOS; ano++) {
            v.add(v.get(ano - 1).multiply(fator).setScale(2, RoundingMode.HALF_EVEN));
        }
        return linha(item.codigoConta(), item.rubrica(), item.titularidade(), v);
    }

    /** Uma linha por contrato, casando os cronogramas de T, T+1 e T+2 pelo id do contrato. */
    private List<LinhaProjecao> parcelas(int exercicio, Titularidade titular) {
        Map<Long, ItemOrcamentoResponse> primeiro = new LinkedHashMap<>();
        Map<Long, BigDecimal[]> valores = new LinkedHashMap<>();
        for (int ano = 0; ano < ANOS; ano++) {
            for (ItemOrcamentoResponse p : orcamentoService.parcelasDerivadas(exercicio + ano, titular)) {
                primeiro.putIfAbsent(p.contratoId(), p);
                valores.computeIfAbsent(p.contratoId(), id -> zeros())[ano] = p.total();
            }
        }
        // Contrato que só começa em T+1 ou T+2 entra na ordem de conta, como os demais
        return primeiro.values().stream()
                .sorted(Comparator.comparing(ItemOrcamentoResponse::codigoConta).thenComparing(ItemOrcamentoResponse::contratoId))
                .map(p -> linha(p.codigoConta(), p.rubrica(), p.titularidade(), List.of(valores.get(p.contratoId()))))
                .toList();
    }

    private static LinhaProjecao total(String rubrica, List<LinhaProjecao> linhas) {
        return linha(null, rubrica, null, valores(ano -> linhas.stream().map(l -> l.valores().get(ano))
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    private static LinhaProjecao linha(String codigo, String rubrica, Titularidade titular, List<BigDecimal> valores) {
        return new LinhaProjecao(codigo, rubrica, titular, valores, valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add));
    }

    private static List<BigDecimal> valores(IntFunction<BigDecimal> porAno) {
        return IntStream.range(0, ANOS).mapToObj(porAno).toList();
    }

    private static BigDecimal[] zeros() {
        BigDecimal[] z = new BigDecimal[ANOS];
        Arrays.fill(z, BigDecimal.ZERO);
        return z;
    }

    private static void validarTaxa(BigDecimal taxa, String alvo) {
        if (taxa == null || taxa.compareTo(BigDecimal.ONE.negate()) <= 0 || taxa.compareTo(TAXA_MAXIMA) >= 0) {
            throw new RegraContabilException("PREMISSA_INVALIDA",
                    "A taxa de reajuste das " + alvo + " deve ficar acima de −100% e abaixo de 1000%");
        }
    }
}
