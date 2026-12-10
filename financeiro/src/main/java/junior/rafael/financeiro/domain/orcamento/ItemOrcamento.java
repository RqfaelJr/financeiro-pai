package junior.rafael.financeiro.domain.orcamento;

import jakarta.persistence.*;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Uma rubrica da grade orçamentária: dotação de janeiro a dezembro de um exercício para uma conta.
 * Uma conta pode ter várias rubricas (ex.: 4.2.1.01 = 13º, PLR, FGTS).
 */
@Entity
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"exercicio", "conta_id", "rubrica"}))
@Getter
@Setter
@NoArgsConstructor
public class ItemOrcamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private int exercicio;

    @ManyToOne(optional = false)
    @JoinColumn(name = "conta_id")
    private Conta conta;

    @Column(nullable = false)
    private String rubrica;

    @Column(length = 1000)
    private String descricao;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Titularidade titularidade;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private GrupoOrcamentario grupo;

    /** Doze valores, índice 0 = janeiro. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "item_orcamento_valor", joinColumns = @JoinColumn(name = "item_id"))
    @OrderColumn(name = "mes_indice")
    @Column(name = "valor", nullable = false, precision = 15, scale = 2)
    private List<BigDecimal> valores = new ArrayList<>();

    public BigDecimal total() {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
