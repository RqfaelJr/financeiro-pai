package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.orcamento.PremissaProjecao;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.PremissaProjecaoRepository;
import junior.rafael.financeiro.request.PremissaProjecaoRequest;
import junior.rafael.financeiro.response.PremissaProjecaoResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/**
 * Projeção trienal AFO (Manual 2.1.2 e 5.4, item 4; aba 7_Projecao_Plurianual_AFO): premissas gravadas por
 * exercício-base.
 */
@Service
@RequiredArgsConstructor
public class ProjecaoTrienalService {

    static final BigDecimal TAXA_PADRAO = new BigDecimal("0.045");

    private final PremissaProjecaoRepository premissaRepository;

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
        if (request.amortizacaoExtraAnual() == null || request.amortizacaoExtraAnual().signum() < 0) {
            throw new RegraContabilException("PREMISSA_INVALIDA", "A amortização extraordinária anual não pode ser negativa");
        }
        PremissaProjecao p = premissaRepository.findByExercicio(exercicio).orElseGet(() -> new PremissaProjecao(exercicio));
        p.setTaxaReceitas(request.taxaReceitas());
        p.setTaxaDespesas(request.taxaDespesas());
        p.setAmortizacaoExtraAnual(request.amortizacaoExtraAnual());
        premissaRepository.save(p);
        return premissas(exercicio);
    }

    private static void validarTaxa(BigDecimal taxa, String alvo) {
        if (taxa == null || taxa.compareTo(BigDecimal.ONE.negate()) <= 0) {
            throw new RegraContabilException("PREMISSA_INVALIDA", "A taxa de reajuste das " + alvo + " deve ser maior que −100%");
        }
    }
}
