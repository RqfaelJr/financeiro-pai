package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;
import junior.rafael.financeiro.repository.ItemOrcamentoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.response.PrevistoRealizadoLinha;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static junior.rafael.financeiro.service.BalancoOrcamentarioService.titularidades;

/**
 * Previsto × realizado por conta e mês (Manual 5.4, item 6.b.iii), com as regras do BO: parcela cheia (juros +
 * amortização) na conta do contrato, abertura, ajustes de contrato e VA fora, e aporte de previdência sem a
 * contrapartida patronal. Captação e resgate ficam em entradaCapital (linhas 2.1 e 2.2 do BO).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PrevistoRealizadoService {

    private static final int MESES = 12;

    private final ItemOrcamentoRepository itemRepository;
    private final OrcamentoService orcamentoService;
    private final PartidaRepository partidaRepository;

    /** Titular nulo = consolidado. 12 linhas por conta com algum valor, por código da conta e mês. */
    public List<PrevistoRealizadoLinha> porContaEMes(int exercicio, Titularidade titular) {
        Map<String, ContaNoAno> contas = new TreeMap<>();
        for (ItemOrcamento item : itemRepository.findByExercicioOrderByContaCodigoAscIdAsc(exercicio)) {
            if (item.getConta().getRegime() == Regime.BENEFICIO_VA || (titular != null && item.getTitularidade() != titular)) {
                continue;
            }
            ContaNoAno c = conta(contas, item.getConta().getCodigo(), item.getConta().getTitulo());
            for (int m = 0; m < MESES; m++) {
                c.previsto[m] = c.previsto[m].add(item.getValores().get(m));
            }
        }
        for (ItemOrcamentoResponse parcela : orcamentoService.parcelasDerivadas(exercicio, titular)) {
            ContaNoAno c = conta(contas, parcela.codigoConta(), parcela.tituloConta());
            for (int m = 0; m < MESES; m++) {
                c.previsto[m] = c.previsto[m].add(parcela.valores().get(m));
            }
        }
        realizado(exercicio, titular, contas);

        List<PrevistoRealizadoLinha> linhas = new ArrayList<>();
        contas.forEach((codigo, c) -> {
            if (zerado(c.previsto) && zerado(c.realizado) && zerado(c.capital)) {
                return;
            }
            for (int m = 0; m < MESES; m++) {
                linhas.add(new PrevistoRealizadoLinha(codigo, c.titulo, m + 1, c.previsto[m], c.realizado[m],
                        c.realizado[m].subtract(c.previsto[m]), c.capital[m]));
            }
        });
        return linhas;
    }

    private void realizado(int exercicio, Titularidade titular, Map<String, ContaNoAno> contas) {
        List<Partida> partidas = partidaRepository.doPeriodo(LocalDate.of(exercicio, 1, 1), LocalDate.of(exercicio, 12, 31),
                titularidades(titular));
        for (LancamentoDoPeriodo l : LancamentoDoPeriodo.agrupar(partidas)) {
            if (l.foraDoOrcamento()) {
                continue;
            }
            int m = l.lancamento().getData().getMonthValue() - 1;
            if (l.origemEfetiva() == OrigemLancamento.PAGAMENTO_PARCELA) {
                // Parcela cheia na conta do contrato; sem vínculo, na conta de passivo debitada (o BO conta a parcela
                // inteira mesmo sem contrato)
                Conta contaDaParcela = l.contrato() != null ? l.contrato().getConta() : l.partidas().stream()
                        .filter(p -> p.getConta().isDividaContratual() && l.naturezaOriginal(p) == Natureza.D)
                        .map(Partida::getConta).findFirst().orElse(null);
                if (contaDaParcela != null) {
                    somar(contas, contaDaParcela, m, l.totalDebitos().multiply(l.sinal()), false);
                    continue;
                }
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
                if (codigo.startsWith("4.")) {
                    somar(contas, conta, m, debito ? valor.negate() : valor, false);
                } else if (codigo.startsWith("3.")) {
                    somar(contas, conta, m, debito ? valor : valor.negate(), false);
                } else if (codigo.startsWith("1.2.") && !comPl) {
                    // Resgate (crédito com caixa) é entrada de capital, como a linha 2.2 do BO
                    somar(contas, conta, m, debito ? valor : comCaixa ? valor : valor.negate(), !debito && comCaixa);
                } else if (conta.isDividaContratual()) {
                    // Captação (crédito com caixa) é entrada de capital, como a linha 2.1 do BO; crédito sem caixa fica fora
                    if (debito) {
                        somar(contas, conta, m, valor, false);
                    } else if (comCaixa) {
                        somar(contas, conta, m, valor, true);
                    }
                }
            }
        }
    }

    private static void somar(Map<String, ContaNoAno> contas, Conta conta, int mes, BigDecimal valor, boolean capital) {
        ContaNoAno c = conta(contas, conta.getCodigo(), conta.getTitulo());
        BigDecimal[] destino = capital ? c.capital : c.realizado;
        destino[mes] = destino[mes].add(valor);
    }

    private static boolean zerado(BigDecimal[] valores) {
        return Arrays.stream(valores).allMatch(v -> v.signum() == 0);
    }

    private static ContaNoAno conta(Map<String, ContaNoAno> contas, String codigo, String titulo) {
        return contas.computeIfAbsent(codigo, k -> new ContaNoAno(titulo));
    }

    private static final class ContaNoAno {
        final String titulo;
        final BigDecimal[] previsto = zeros();
        final BigDecimal[] realizado = zeros();
        final BigDecimal[] capital = zeros();

        ContaNoAno(String titulo) {
            this.titulo = titulo;
        }

        private static BigDecimal[] zeros() {
            BigDecimal[] z = new BigDecimal[MESES];
            Arrays.fill(z, BigDecimal.ZERO);
            return z;
        }
    }
}
