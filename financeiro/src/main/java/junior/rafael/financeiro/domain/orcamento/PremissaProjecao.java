package junior.rafael.financeiro.domain.orcamento;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

/** Premissas da projeção trienal AFO de um exercício-base (Manual 5.4, item 4; aba 7, quadro 1). */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class PremissaProjecao {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private int exercicio;

    /** Reajuste anual das receitas em T+1 e T+2 (0,045 = 4,5%). */
    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal taxaReceitas;

    /** Reajuste anual das despesas fixas e correntes em T+1 e T+2. */
    @Column(nullable = false, precision = 7, scale = 4)
    private BigDecimal taxaDespesas;

    /** Amortização extraordinária (Avalanche) estimada em cada um dos três anos. */
    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amortizacaoExtraAnual;

    public PremissaProjecao(int exercicio) {
        this.exercicio = exercicio;
    }
}
