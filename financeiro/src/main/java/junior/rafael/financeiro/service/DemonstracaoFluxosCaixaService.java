package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.response.DfcResponse;
import junior.rafael.financeiro.response.DfcResponse.LinhaDfc;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

import static junior.rafael.financeiro.service.BalancoOrcamentarioService.razao;
import static junior.rafael.financeiro.service.BalancoOrcamentarioService.titularidades;

/**
 * Demonstração dos Fluxos de Caixa (Manual 2.2.1 e 5.4; aba DFC_Fluxos_Caixa): os mesmos movimentos de caixa do BF,
 * classificados pelo {@code classificacaoDfc} da contrapartida. Diferente do BF, os juros da parcela ficam em
 * Operacional 2.3 e só a amortização vai para Financiamento 6.1. Contrapartida "Não se aplica" vai para Outros.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DemonstracaoFluxosCaixaService {

    private static final String OUTROS = "O";
    private static final String SALDO_INICIAL = "SI";
    private static final String SALDO_FINAL_BF = "SFBF";
    /** Grupos PCASP Familiar de cada linha analítica (coluna Conta); espelha linha(conta, entrada) e a parcela. */
    private static final Map<String, String> CONTAS = Map.ofEntries(
            Map.entry("1.1", "4.1 / 1.1.3"),
            Map.entry("1.2", "4.3"),
            Map.entry("1.3", "4.2"),
            Map.entry("2.1", "3.2.1"),
            Map.entry("2.2", "3"),
            Map.entry("2.3", "3.6.2"),
            Map.entry("3.1", "1.2"),
            Map.entry("4.1", "1.2"),
            Map.entry("5.1", "2.1 / 2.2"),
            Map.entry("6.1", "2.1 / 2.2"),
            Map.entry("6.2", "2.1 / 2.2"),
            Map.entry(SALDO_INICIAL, "1.1.1"),
            Map.entry(SALDO_FINAL_BF, "1.1.1"));
    /** Linhas que crescem com entrada de caixa; as demais crescem com saída. */
    private static final Set<String> LINHAS_DE_INGRESSO = Set.of("1.1", "1.2", "1.3", "3.1", "5.1", OUTROS);

    private final MovimentosDeCaixa movimentosDeCaixa;

    public DfcResponse dfc(Periodicidade periodicidade, int ano, Integer periodo, Titularidade titularidade) {
        PeriodoRelatorio atual = PeriodoRelatorio.de(periodicidade, ano, periodo);
        PeriodoRelatorio anterior = atual.anterior();
        Map<String, BigDecimal> a = apurar(fluxos(atual, titularidade));
        Map<String, BigDecimal> b = apurar(fluxos(anterior, titularidade));
        Function<String[], LinhaDfc> linha = l -> new LinhaDfc(l[0], CONTAS.getOrDefault(l[0], ""), l[1], Integer.parseInt(l[2]),
                a.getOrDefault(l[0], BigDecimal.ZERO), b.getOrDefault(l[0], BigDecimal.ZERO));

        List<LinhaDfc> operacionais = linhas(linha,
                "1", "1. INGRESSOS OPERACIONAIS", "1",
                "1.1", "Remuneração do Trabalho / Proventos Líquidos", "2",
                "1.2", "Receitas Patrimoniais / Rendimentos de Aplicações", "2",
                "1.3", "Outras Receitas Operacionais / Renda Extra", "2",
                "2", "2. DESEMBOLSOS OPERACIONAIS", "1",
                "2.1", "Despesas Fixas Obrigatórias — Pensões Alimentícias", "2",
                "2.2", "Despesas Operacionais, Utilidades & Gás", "2",
                "2.3", "Juros e Encargos da Dívida", "2",
                "A", "FLUXO DE CAIXA LÍQUIDO DAS ATIVIDADES OPERACIONAIS (A = 1 − 2)", "1");
        List<LinhaDfc> investimento = linhas(linha,
                "3", "3. INGRESSOS DE INVESTIMENTO", "1",
                "3.1", "Alienação de Bens / Resgates de Ativos", "2",
                "4", "4. DESEMBOLSOS DE INVESTIMENTO", "1",
                "4.1", "Aquisição de Bens / Investimentos e Reserva", "2",
                "B", "FLUXO DE CAIXA LÍQUIDO DAS ATIVIDADES DE INVESTIMENTO (B = 3 − 4)", "1");
        List<LinhaDfc> financiamento = linhas(linha,
                "5", "5. INGRESSOS DE FINANCIAMENTO", "1",
                "5.1", "Operações de Crédito (Novos Empréstimos — Norma 1)", "2",
                "6", "6. DESEMBOLSOS DE FINANCIAMENTO", "1",
                "6.1", "Amortização da Dívida — Parcelas Contratuais Vigentes", "2",
                "6.2", "Amortização da Dívida — Extraordinária (Método Avalanche)", "2",
                "C", "FLUXO DE CAIXA LÍQUIDO DAS ATIVIDADES DE FINANCIAMENTO (C = 5 − 6)", "1");
        List<LinhaDfc> outros = linhas(linha,
                OUTROS, "OUTROS FLUXOS NÃO CLASSIFICADOS (entradas − saídas)", "1");
        List<LinhaDfc> conciliacao = linhas(linha,
                "VAR", "Variação líquida de caixa e equivalentes (A + B + C + Outros)", "1",
                SALDO_INICIAL, "(+) Saldo inicial em espécie de caixa e equivalentes", "2",
                "SF", "(=) Saldo final em espécie pela DFC", "1",
                SALDO_FINAL_BF, "Saldo final em espécie no Balanço Financeiro (BF)", "2",
                "DIF", "Diferença contábil de fechamento (DFC − BF)", "1");
        boolean conciliado = a.get("DIF").signum() == 0 && b.get("DIF").signum() == 0;

        DfcResponse.Indicadores indicadores = new DfcResponse.Indicadores(a.get("A"), razao(a.get("A"), a.get("1")),
                razao(a.get("A"), a.get("6")), razao(a.get("6"), a.get("1")));

        return new DfcResponse(periodicidade.name(), ano, atual.periodo(), atual.inicio(), atual.fim(), anterior.inicio(),
                anterior.fim(), titularidade, operacionais, investimento, financiamento, outros, conciliacao, conciliado,
                indicadores);
    }

    /** Valores das linhas analíticas no período, com o saldo inicial e o saldo final do BF. */
    private Map<String, BigDecimal> fluxos(PeriodoRelatorio p, Titularidade titular) {
        List<Titularidade> titulares = titularidades(titular);
        Map<String, BigDecimal> valores = new HashMap<>();
        valores.put(SALDO_INICIAL, movimentosDeCaixa.saldoInicial(p, titulares));
        valores.put(SALDO_FINAL_BF, movimentosDeCaixa.saldoFinal(p, titulares));
        for (MovimentosDeCaixa.Movimento m : movimentosDeCaixa.doPeriodo(p, titulares)) {
            boolean parcela = m.lancamento().origemEfetiva() == OrigemLancamento.PAGAMENTO_PARCELA;
            BigDecimal juros = BigDecimal.ZERO; // saídas positivas, como a amortização
            BigDecimal amortizacao = BigDecimal.ZERO;
            for (MovimentosDeCaixa.Parte parte : m.partes()) {
                Conta conta = parte.contrapartida() == null ? null : parte.contrapartida().getConta();
                if (parcela && conta != null && conta.getCodigo().startsWith("3.6.2.")) {
                    juros = juros.add(parte.valor().negate());
                } else if (parcela && conta != null && conta.getCodigo().startsWith("2.")
                        && conta.getClassificacaoDfc() == ClassificacaoDfc.OPERACIONAL) {
                    // Parcela de compra no cartão (2.1.2.x) segue a conta: despesa operacional, como a fatura comum
                    somar(valores, "2.2", parte.valor().negate());
                } else if (parcela && conta != null && conta.getCodigo().startsWith("2.")) {
                    amortizacao = amortizacao.add(parte.valor().negate());
                } else {
                    String linha = conta == null ? OUTROS : linha(conta, parte.entradaOriginal());
                    somar(valores, linha, LINHAS_DE_INGRESSO.contains(linha) ? parte.valor() : parte.valor().negate());
                }
            }
            if (parcela) {
                somar(valores, "2.3", juros);
                dividirAmortizacao(amortizacao, juros.abs(), m.lancamento().contrato(), valores);
            }
        }
        return valores;
    }

    /**
     * Amortização do pagamento de parcela (positiva; negativa no estorno): até (parcela do contrato − juros) em 6.1,
     * o excedente em 6.2 (Avalanche). Sem contrato ou sem parcela, tudo em 6.1.
     */
    private static void dividirAmortizacao(BigDecimal amortizacao, BigDecimal juros, ContratoPassivo contrato,
                                           Map<String, BigDecimal> valores) {
        BigDecimal limite = contrato == null || contrato.getValorParcela() == null
                ? amortizacao.abs() : contrato.getValorParcela().subtract(juros).max(BigDecimal.ZERO);
        BigDecimal normal = amortizacao.abs().min(limite);
        if (amortizacao.signum() < 0) {
            normal = normal.negate();
        }
        somar(valores, "6.1", normal);
        somar(valores, "6.2", amortizacao.subtract(normal));
    }

    /** Linha da DFC pela atividade da contrapartida (a transitória da folha conta como operacional) e pelo sentido. */
    private static String linha(Conta conta, boolean entrada) {
        String codigo = conta.getCodigo();
        ClassificacaoDfc dfc = codigo.startsWith("1.1.3.") ? ClassificacaoDfc.OPERACIONAL : conta.getClassificacaoDfc();
        if (dfc == null) {
            return OUTROS;
        }
        return switch (dfc) {
            // Receita e despesa ficam na sua linha nos dois sentidos (devolução creditada em despesa reduz o
            // desembolso); só as contas fora do resultado (ex.: fatura do cartão) seguem o sentido do caixa
            case OPERACIONAL -> codigo.startsWith("4.1.") || codigo.startsWith("1.1.3.") ? "1.1"
                    : codigo.startsWith("4.3.") ? "1.2"
                    : codigo.startsWith("4.") ? "1.3"
                    : codigo.startsWith("3.2.1.") ? "2.1"
                    : codigo.startsWith("3.6.2.") ? "2.3"
                    : codigo.startsWith("3.") ? "2.2"
                    : entrada ? "1.3" : "2.2";
            case INVESTIMENTO -> entrada ? "3.1" : "4.1";
            case FINANCIAMENTO -> entrada ? "5.1" : "6.2";
            case NAO_SE_APLICA -> OUTROS;
        };
    }

    /** Totais de grupo, fluxos líquidos e conciliação a partir das linhas analíticas. */
    private static Map<String, BigDecimal> apurar(Map<String, BigDecimal> v) {
        Function<String, BigDecimal> g = ref -> v.getOrDefault(ref, BigDecimal.ZERO);
        v.put("1", g.apply("1.1").add(g.apply("1.2")).add(g.apply("1.3")));
        v.put("2", g.apply("2.1").add(g.apply("2.2")).add(g.apply("2.3")));
        v.put("A", g.apply("1").subtract(g.apply("2")));
        v.put("3", g.apply("3.1"));
        v.put("4", g.apply("4.1"));
        v.put("B", g.apply("3").subtract(g.apply("4")));
        v.put("5", g.apply("5.1"));
        v.put("6", g.apply("6.1").add(g.apply("6.2")));
        v.put("C", g.apply("5").subtract(g.apply("6")));
        v.put("VAR", g.apply("A").add(g.apply("B")).add(g.apply("C")).add(g.apply(OUTROS)));
        v.put("SF", g.apply(SALDO_INICIAL).add(g.apply("VAR")));
        v.put("DIF", g.apply("SF").subtract(g.apply(SALDO_FINAL_BF)));
        return v;
    }

    /** Linhas a partir de trios (referência, título, nível). */
    private static List<LinhaDfc> linhas(Function<String[], LinhaDfc> linha, String... trios) {
        List<LinhaDfc> lista = new ArrayList<>();
        for (int i = 0; i < trios.length; i += 3) {
            lista.add(linha.apply(new String[]{trios[i], trios[i + 1], trios[i + 2]}));
        }
        return lista;
    }

    private static void somar(Map<String, BigDecimal> valores, String linha, BigDecimal valor) {
        valores.merge(linha, valor, BigDecimal::add);
    }
}
