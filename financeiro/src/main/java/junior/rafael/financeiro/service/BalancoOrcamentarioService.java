package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.AlteracaoOrcamentaria;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;
import junior.rafael.financeiro.repository.AlteracaoOrcamentariaRepository;
import junior.rafael.financeiro.repository.ItemOrcamentoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.response.BoResponse.LinhaDespesa;
import junior.rafael.financeiro.response.BoResponse.LinhaReceita;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Balanço Orçamentário (Manual 2.2.1 e 5.4; aba BO_Balanco_Orcamentario): previsão e dotação do orçamento × o
 * realizado nos lançamentos. Decisões de 16/12/2026 em docs/superpowers/specs/2026-12-16-bo-bf-design.md: parcela
 * cheia na 4.1, aporte de previdência na 4.3, VA, abertura e ajustes de contrato fora.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BalancoOrcamentarioService {

    private static final Map<String, String> RECEITAS = titulos(
            "1", "RECEITAS CORRENTES",
            "1.1", "Remuneração do Trabalho / Salário",
            "1.2", "Receitas Patrimoniais / Rendimentos",
            "1.3", "Outras Receitas Correntes / Renda Extra",
            "2", "RECEITAS DE CAPITAL",
            "2.1", "Operações de Crédito (Novas Captações — Norma 1)",
            "2.2", "Alienação de Bens / Resgates");
    private static final Map<String, String> DESPESAS = titulos(
            "3", "DESPESAS CORRENTES",
            "3.1", "Juros e Encargos da Dívida",
            "3.2", "Outras Despesas Correntes — Obrigatórias / Pensões",
            "3.3", "Outras Despesas Correntes — Habitação, Saúde, Transporte e Variáveis",
            "4", "DESPESAS DE CAPITAL",
            "4.1", "Amortização da Dívida — Parcelas Contratuais",
            "4.2", "Amortização da Dívida — Extraordinária (Método Avalanche)",
            "4.3", "Investimentos / Formação de Reserva (Previdência)");
    /** Grupos PCASP Familiar de cada linha analítica (coluna Conta); espelha linhaDaConta e o realizado. */
    private static final Map<String, String> CONTAS = titulos(
            "1.1", "4.1",
            "1.2", "4.3",
            "1.3", "4.2",
            "2.1", "2.1 / 2.2",
            "2.2", "1.2",
            "3.1", "3.6.2",
            "3.2", "3.2.1",
            "3.3", "3",
            "4.1", "2.1 / 2.2",
            "4.2", "2.1 / 2.2",
            "4.3", "1.2");
    private static final int INICIAL = 0;
    private static final int ATUALIZADA = 1;
    private static final int REALIZADA = 2;

    private final ItemOrcamentoRepository itemRepository;
    private final AlteracaoOrcamentariaRepository alteracaoRepository;
    private final PartidaRepository partidaRepository;
    private final OrcamentoService orcamentoService;

    public BoResponse bo(Periodicidade periodicidade, int ano, Integer periodo, Titularidade titularidade) {
        PeriodoRelatorio p = PeriodoRelatorio.de(periodicidade, ano, periodo);
        Map<String, BigDecimal[]> valores = new HashMap<>();
        BigDecimal dotacaoVariavel = previsao(p, titularidade, valores);
        realizado(p, titularidade, valores);

        List<LinhaReceita> receitas = new ArrayList<>();
        RECEITAS.forEach((ref, titulo) -> receitas.add(receita(ref, titulo, coluna(valores, ref))));
        List<LinhaDespesa> despesas = new ArrayList<>();
        DESPESAS.forEach((ref, titulo) -> despesas.add(despesa(ref, titulo, coluna(valores, ref))));

        BigDecimal[] i = coluna(valores, "1", "2");
        BigDecimal[] iii = coluna(valores, "3", "4");
        BigDecimal[] deficit = new BigDecimal[3];
        BigDecimal[] superavit = new BigDecimal[3];
        BigDecimal[] geral = new BigDecimal[3];
        for (int c = 0; c < 3; c++) {
            deficit[c] = iii[c].subtract(i[c]).max(BigDecimal.ZERO);
            superavit[c] = i[c].subtract(iii[c]).max(BigDecimal.ZERO);
            geral[c] = i[c].add(deficit[c]);
        }
        boolean balanceado = true;
        for (int c = 0; c < 3; c++) {
            balanceado &= geral[c].compareTo(iii[c].add(superavit[c])) == 0;
        }

        BigDecimal rigidez = razao(coluna(valores, "3")[ATUALIZADA].subtract(dotacaoVariavel)
                .add(coluna(valores, "4.1")[ATUALIZADA]), i[ATUALIZADA]);
        BoResponse.Indicadores indicadores = new BoResponse.Indicadores(
                coluna(valores, "1")[REALIZADA].subtract(coluna(valores, "3")[REALIZADA]),
                i[REALIZADA].subtract(iii[REALIZADA]),
                rigidez,
                razao(i[REALIZADA], i[ATUALIZADA]),
                razao(iii[REALIZADA], iii[ATUALIZADA]));

        return new BoResponse(periodicidade.name(), ano, p.periodo(), p.inicio(), p.fim(), titularidade,
                receitas, receita("I", "TOTAL DAS RECEITAS ORÇAMENTÁRIAS (I)", i),
                semSaldo(receita("II", "DÉFICIT ORÇAMENTÁRIO (II)", deficit)),
                receita("I+II", "TOTAL GERAL (I + II)", geral),
                despesas, despesa("III", "TOTAL DAS DESPESAS ORÇAMENTÁRIAS (III)", iii),
                semSaldo(despesa("IV", "SUPERÁVIT ORÇAMENTÁRIO (IV)", superavit)),
                despesa("III+IV", "TOTAL GERAL (III + IV)", somar(iii, superavit)),
                balanceado, indicadores);
    }

    /**
     * Previsão e dotação dos meses do período. Atualizada = grade atual; inicial = atual menos as alterações
     * orçamentárias desses meses. Devolve a dotação atualizada dos gastos variáveis (para o índice de rigidez).
     */
    private BigDecimal previsao(PeriodoRelatorio p, Titularidade titular, Map<String, BigDecimal[]> valores) {
        Map<Long, BigDecimal[]> alteracoes = new HashMap<>();
        for (AlteracaoOrcamentaria a : alteracaoRepository.findByItemExercicioOrderByRegistradoEmDescIdDesc(p.ano())) {
            BigDecimal[] porMes = alteracoes.computeIfAbsent(a.getItem().getId(), id -> zeros(12));
            int m = a.getDataVigencia().getMonthValue() - 1;
            porMes[m] = porMes[m].add(a.getValorNovo().subtract(a.getValorAnterior()));
        }
        BigDecimal variavel = BigDecimal.ZERO;
        for (ItemOrcamento item : itemRepository.findByExercicioOrderByContaCodigoAscIdAsc(p.ano())) {
            String linha = linhaDaConta(item.getConta());
            if (linha == null || (titular != null && item.getTitularidade() != titular)) {
                continue;
            }
            BigDecimal[] delta = alteracoes.getOrDefault(item.getId(), zeros(12));
            for (int m : p.meses()) {
                BigDecimal atual = item.getValores().get(m);
                somar(valores, linha, INICIAL, atual.subtract(delta[m]));
                somar(valores, linha, ATUALIZADA, atual);
                if (item.getGrupo() == GrupoOrcamentario.GASTO_VARIAVEL) {
                    variavel = variavel.add(atual);
                }
            }
        }
        for (ItemOrcamentoResponse parcela : orcamentoService.parcelasDerivadas(p.ano(), titular)) {
            for (int m : p.meses()) {
                somar(valores, "4.1", INICIAL, parcela.valores().get(m));
                somar(valores, "4.1", ATUALIZADA, parcela.valores().get(m));
            }
        }
        return variavel;
    }

    private void realizado(PeriodoRelatorio p, Titularidade titular, Map<String, BigDecimal[]> valores) {
        List<Partida> partidas = partidaRepository.doPeriodo(p.inicio(), p.fim(), titularidades(titular));
        for (LancamentoDoPeriodo l : LancamentoDoPeriodo.agrupar(partidas)) {
            if (l.foraDoOrcamento()) {
                continue;
            }
            if (l.origemEfetiva() == OrigemLancamento.PAGAMENTO_PARCELA) {
                BigDecimal[] partes = LancamentoDoPeriodo.dividirParcela(l.totalDebitos().multiply(l.sinal()), l.contrato());
                somar(valores, "4.1", REALIZADA, partes[0]);
                somar(valores, "4.2", REALIZADA, partes[1]);
                continue;
            }
            boolean comCaixa = l.temConta("1.1.1.");
            boolean comPl = l.temConta("2.3.");
            for (Partida partida : l.partidas()) {
                Conta conta = partida.getConta();
                if (conta.getRegime() == Regime.BENEFICIO_VA) {
                    continue;
                }
                boolean debito = l.naturezaOriginal(partida) == Natureza.D;
                BigDecimal valor = partida.getValor().multiply(l.sinal());
                String codigo = conta.getCodigo();
                if (codigo.startsWith("3.") || codigo.startsWith("4.")) {
                    // Despesa cresce a débito; receita, a crédito
                    boolean cresce = codigo.startsWith("3.") == debito;
                    somar(valores, linhaDaConta(conta), REALIZADA, cresce ? valor : valor.negate());
                } else if (codigo.startsWith("1.2.") && !comPl) {
                    // Contrapartida patronal e rentabilidade (contra o PL) não são aporte do orçamento
                    if (!debito && comCaixa) {
                        somar(valores, "2.2", REALIZADA, valor);
                    } else {
                        somar(valores, "4.3", REALIZADA, debito ? valor : valor.negate());
                    }
                } else if (conta.isDividaContratual()) {
                    if (debito) {
                        somar(valores, "4.2", REALIZADA, valor);
                    } else if (comCaixa) {
                        somar(valores, "2.1", REALIZADA, valor);
                    }
                }
            }
        }
    }

    /** Linha do BO para a conta do item ou da partida; nula quando a conta não é orçamentária. */
    private static String linhaDaConta(Conta conta) {
        if (conta.getRegime() == Regime.BENEFICIO_VA) {
            return null;
        }
        String codigo = conta.getCodigo();
        if (codigo.startsWith("4.1.")) return "1.1";
        if (codigo.startsWith("4.2.")) return "1.3";
        if (codigo.startsWith("4.3.")) return "1.2";
        if (codigo.startsWith("3.6.2.")) return "3.1";
        if (codigo.startsWith("3.2.1.")) return "3.2";
        if (codigo.startsWith("3.")) return "3.3";
        if (codigo.startsWith("1.2.")) return "4.3";
        return null;
    }

    private static LinhaReceita receita(String ref, String titulo, BigDecimal[] v) {
        return new LinhaReceita(ref, CONTAS.getOrDefault(ref, ""), titulo, nivel(ref), v[INICIAL], v[ATUALIZADA], v[REALIZADA],
                v[ATUALIZADA].subtract(v[REALIZADA]));
    }

    private static LinhaDespesa despesa(String ref, String titulo, BigDecimal[] v) {
        return new LinhaDespesa(ref, CONTAS.getOrDefault(ref, ""), titulo, nivel(ref), v[INICIAL], v[ATUALIZADA], v[REALIZADA], v[REALIZADA],
                v[REALIZADA], v[ATUALIZADA].subtract(v[REALIZADA]));
    }

    private static LinhaReceita semSaldo(LinhaReceita l) {
        return new LinhaReceita(l.referencia(), l.codigoConta(), l.titulo(), l.nivel(), l.previsaoInicial(), l.previsaoAtualizada(),
                l.realizada(), BigDecimal.ZERO);
    }

    private static LinhaDespesa semSaldo(LinhaDespesa l) {
        return new LinhaDespesa(l.referencia(), l.codigoConta(), l.titulo(), l.nivel(), l.dotacaoInicial(), l.dotacaoAtualizada(),
                l.empenhada(), l.liquidada(), l.paga(), BigDecimal.ZERO);
    }

    /** Totais: seção ("1") soma as suas linhas ("1.1", "1.2"…); totais e títulos de seção não têm ponto. */
    private static int nivel(String ref) {
        return ref.contains(".") ? 2 : 1;
    }

    /** Soma das linhas analíticas sob as referências dadas ("1" → 1.1, 1.2, 1.3). */
    private static BigDecimal[] coluna(Map<String, BigDecimal[]> valores, String... refs) {
        BigDecimal[] total = zeros(3);
        for (Map.Entry<String, BigDecimal[]> e : valores.entrySet()) {
            for (String ref : refs) {
                if (e.getKey().equals(ref) || e.getKey().startsWith(ref + ".")) {
                    total = somar(total, e.getValue());
                }
            }
        }
        return total;
    }

    private static void somar(Map<String, BigDecimal[]> valores, String linha, int coluna, BigDecimal valor) {
        BigDecimal[] v = valores.computeIfAbsent(linha, l -> zeros(3));
        v[coluna] = v[coluna].add(valor);
    }

    private static BigDecimal[] somar(BigDecimal[] a, BigDecimal[] b) {
        BigDecimal[] r = new BigDecimal[a.length];
        for (int c = 0; c < a.length; c++) {
            r[c] = a[c].add(b[c]);
        }
        return r;
    }

    static BigDecimal razao(BigDecimal numerador, BigDecimal denominador) {
        return denominador.signum() == 0 ? null : numerador.divide(denominador, 4, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal[] zeros(int n) {
        BigDecimal[] z = new BigDecimal[n];
        Arrays.fill(z, BigDecimal.ZERO);
        return z;
    }

    static List<Titularidade> titularidades(Titularidade titularidade) {
        return titularidade == null ? Arrays.asList(Titularidade.values()) : List.of(titularidade);
    }

    private static Map<String, String> titulos(String... pares) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put(pares[i], pares[i + 1]);
        }
        return m;
    }
}
