package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.BfResponse;
import junior.rafael.financeiro.response.BfResponse.LinhaBf;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static junior.rafael.financeiro.service.BalancoOrcamentarioService.razao;
import static junior.rafael.financeiro.service.BalancoOrcamentarioService.titularidades;

/**
 * Balanço Financeiro (Manual 2.2.1 e 5.4; aba BF_Balanco_Financeiro): ingressos × dispêndios do caixa (1.1.1.x).
 * O efeito de cada lançamento no caixa é rateado entre as partidas do outro lado e classificado pela conta de
 * contrapartida; pagamento de parcela vai inteiro para amortização, como no BO.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BalancoFinanceiroService {

    private static final String CAIXA = "1.1.1.";
    private static final String SALDO_ANTERIOR = "4";
    private static final String SALDO_SEGUINTE = "8";

    private static final Map<String, String> INGRESSOS = titulos(
            "1", "RECEITAS ORÇAMENTÁRIAS (I)",
            "1.1", "Receitas Correntes",
            "1.1.1", "Remuneração do Trabalho / Salário Líquido",
            "1.1.2", "Receitas Patrimoniais / Rendimentos",
            "1.1.3", "Outras Receitas Correntes / Renda Extra",
            "1.2", "Receitas de Capital",
            "1.2.1", "Operações de Crédito (Novas Captações — Norma 1)",
            "1.2.2", "Alienação de Bens / Resgates de Ativos",
            "2", "TRANSFERÊNCIAS FINANCEIRAS RECEBIDAS (II)",
            "3", "RECEBIMENTOS EXTRAORÇAMENTÁRIOS (III)",
            SALDO_ANTERIOR, "SALDO EM ESPÉCIE DO PERÍODO ANTERIOR (IV)");
    private static final Map<String, String> DISPENDIOS = titulos(
            "5", "DESPESAS ORÇAMENTÁRIAS (V)",
            "5.1", "Despesas Correntes",
            "5.1.1", "Juros e Encargos da Dívida",
            "5.1.2", "Outras Despesas Correntes — Pensões Fixas Obrigatórias",
            "5.1.3", "Outras Despesas Correntes — Manutenção, Saúde e Variáveis",
            "5.2", "Despesas de Capital",
            "5.2.1", "Amortização da Dívida — Parcelas Contratuais",
            "5.2.2", "Amortização da Dívida — Extraordinária (Método Avalanche)",
            "5.2.3", "Investimentos / Formação de Reserva",
            "6", "TRANSFERÊNCIAS FINANCEIRAS CONCEDIDAS (VI)",
            "7", "PAGAMENTOS EXTRAORÇAMENTÁRIOS (VII)",
            SALDO_SEGUINTE, "SALDO EM ESPÉCIE PARA O PERÍODO SEGUINTE (VIII)");
    /** Linhas que crescem com entrada de caixa; as demais crescem com saída. */
    private static final Set<String> LINHAS_DE_INGRESSO = Set.of("1.1.1", "1.1.2", "1.1.3", "1.2.1", "1.2.2", "2", "3");

    private final PartidaRepository partidaRepository;

    public BfResponse bf(Periodicidade periodicidade, int ano, Integer periodo, Titularidade titularidade) {
        PeriodoRelatorio atual = PeriodoRelatorio.de(periodicidade, ano, periodo);
        PeriodoRelatorio anterior = atual.anterior();
        Map<String, BigDecimal> a = fluxos(atual, titularidade);
        Map<String, BigDecimal> b = fluxos(anterior, titularidade);

        List<LinhaBf> ingressos = new ArrayList<>();
        INGRESSOS.forEach((ref, titulo) -> ingressos.add(linha(ref, titulo, a, b)));
        List<LinhaBf> dispendios = new ArrayList<>();
        DISPENDIOS.forEach((ref, titulo) -> dispendios.add(linha(ref, titulo, a, b)));
        LinhaBf totalIngressos = new LinhaBf("I+II+III+IV", "TOTAL DOS INGRESSOS (I + II + III + IV)", 1,
                total(a, "1", "2", "3", SALDO_ANTERIOR), total(b, "1", "2", "3", SALDO_ANTERIOR));
        LinhaBf totalDispendios = new LinhaBf("V+VI+VII+VIII", "TOTAL DOS DISPÊNDIOS (V + VI + VII + VIII)", 1,
                total(a, "5", "6", "7", SALDO_SEGUINTE), total(b, "5", "6", "7", SALDO_SEGUINTE));
        boolean equilibrado = totalIngressos.atual().compareTo(totalDispendios.atual()) == 0
                && totalIngressos.anterior().compareTo(totalDispendios.anterior()) == 0;

        BfResponse.Indicadores indicadores = new BfResponse.Indicadores(
                total(a, SALDO_SEGUINTE).subtract(total(a, SALDO_ANTERIOR)),
                razao(total(a, "5.2.1", "5.1.2"), total(a, "1")),
                razao(total(a, SALDO_SEGUINTE), total(a, "5")));

        return new BfResponse(periodicidade.name(), ano, atual.periodo(), atual.inicio(), atual.fim(), anterior.inicio(),
                anterior.fim(), titularidade, ingressos, totalIngressos, dispendios, totalDispendios, equilibrado, indicadores);
    }

    /** Valores das linhas analíticas do BF no período, com os saldos de caixa no início (4) e no fim (8). */
    private Map<String, BigDecimal> fluxos(PeriodoRelatorio p, Titularidade titular) {
        List<Titularidade> titulares = titularidades(titular);
        Map<String, BigDecimal> valores = new HashMap<>();
        valores.put(SALDO_ANTERIOR, partidaRepository.caixaNoInicio(p.inicio(), p.fim(), titulares, OrigemLancamento.ABERTURA, Natureza.D));
        // Saldo final pela soma das partidas, não pelo fluxo: assim o EQUILIBRADO confere o rateio
        valores.put(SALDO_SEGUINTE, partidaRepository.caixaAte(p.fim(), titulares, Natureza.D));

        for (LancamentoDoPeriodo l : LancamentoDoPeriodo.agrupar(partidaRepository.doPeriodo(p.inicio(), p.fim(), titulares))) {
            if (l.origemEfetiva() == OrigemLancamento.ABERTURA && !l.estorno()) {
                continue;
            }
            BigDecimal efeito = BigDecimal.ZERO; // débitos − créditos no caixa
            for (Partida partida : l.partidas()) {
                if (partida.getConta().getCodigo().startsWith(CAIXA)) {
                    efeito = efeito.add(partida.getNatureza() == Natureza.D ? partida.getValor() : partida.getValor().negate());
                }
            }
            if (efeito.signum() == 0) {
                continue; // não mexe no caixa ou é transferência entre contas do caixa
            }
            boolean entrada = efeito.signum() > 0;
            if (l.origemEfetiva() == OrigemLancamento.PAGAMENTO_PARCELA) {
                BigDecimal[] partes = LancamentoDoPeriodo.dividirParcela(efeito.negate(), l.contrato());
                somar(valores, "5.2.1", partes[0]);
                somar(valores, "5.2.2", partes[1]);
                continue;
            }
            ratear(l, efeito.abs(), entrada, valores);
        }
        return valores;
    }

    /**
     * Rateia o efeito no caixa entre as partidas do outro lado que não são caixa, na proporção dos valores (o resto
     * do arredondamento vai para a última). A linha sai da contrapartida no sentido original (o estorno usa o do
     * estornado) e o valor entra positivo quando o caixa anda no sentido da linha.
     */
    private static void ratear(LancamentoDoPeriodo l, BigDecimal efeito, boolean entrada, Map<String, BigDecimal> valores) {
        Natureza outroLado = entrada ? Natureza.C : Natureza.D;
        List<Partida> contrapartidas = l.partidas().stream()
                .filter(p -> p.getNatureza() == outroLado && !p.getConta().getCodigo().startsWith(CAIXA))
                .toList();
        if (contrapartidas.isEmpty()) {
            somar(valores, entrada ? "3" : "7", efeito);
            return;
        }
        boolean entradaOriginal = l.estorno() != entrada;
        BigDecimal base = contrapartidas.stream().map(Partida::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal restante = efeito;
        for (int i = 0; i < contrapartidas.size(); i++) {
            Partida p = contrapartidas.get(i);
            BigDecimal parte = i == contrapartidas.size() - 1 ? restante
                    : efeito.multiply(p.getValor()).divide(base, 2, RoundingMode.HALF_EVEN);
            restante = restante.subtract(parte);
            String linha = linha(p.getConta().getCodigo(), entradaOriginal);
            boolean noSentido = LINHAS_DE_INGRESSO.contains(linha) == entrada;
            somar(valores, linha, noSentido ? parte : parte.negate());
        }
    }

    /** Linha do BF pela conta de contrapartida e pelo sentido original do caixa. */
    private static String linha(String codigo, boolean entrada) {
        if (codigo.startsWith("4.1.") || codigo.startsWith("1.1.3.")) return "1.1.1";
        if (codigo.startsWith("4.3.")) return "1.1.2";
        if (codigo.startsWith("4.2.")) return "1.1.3";
        if (codigo.startsWith("2.1.") || codigo.startsWith("2.2.")) return entrada ? "1.2.1" : "5.2.2";
        if (codigo.startsWith("1.2.")) return entrada ? "1.2.2" : "5.2.3";
        if (codigo.startsWith("2.3.")) return entrada ? "2" : "6";
        if (codigo.startsWith("3.6.2.")) return "5.1.1";
        if (codigo.startsWith("3.2.1.")) return "5.1.2";
        if (codigo.startsWith("3.")) return "5.1.3";
        return entrada ? "3" : "7";
    }

    private static LinhaBf linha(String ref, String titulo, Map<String, BigDecimal> a, Map<String, BigDecimal> b) {
        return new LinhaBf(ref, titulo, ref.split("\\.").length, total(a, ref), total(b, ref));
    }

    /** Soma das linhas sob as referências dadas ("5" → 5.1.1, 5.1.2…). */
    private static BigDecimal total(Map<String, BigDecimal> valores, String... refs) {
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, BigDecimal> e : valores.entrySet()) {
            for (String ref : refs) {
                if (e.getKey().equals(ref) || e.getKey().startsWith(ref + ".")) {
                    total = total.add(e.getValue());
                }
            }
        }
        return total;
    }

    private static void somar(Map<String, BigDecimal> valores, String linha, BigDecimal valor) {
        valores.merge(linha, valor, BigDecimal::add);
    }

    private static Map<String, String> titulos(String... pares) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            m.put(pares[i], pares[i + 1]);
        }
        return m;
    }
}
