package junior.rafael.financeiro.domain.orcamento;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Mudança da dotação de um mês de um item depois da dotação inicial (Manual 5.3.1, etapa 3). */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class AlteracaoOrcamentaria {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "item_id")
    private ItemOrcamento item;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valorAnterior;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valorNovo;

    /** 1º dia do mês alterado. */
    @Column(nullable = false)
    private LocalDate dataVigencia;

    @Column(nullable = false, length = 1000)
    private String motivo;

    @Column(nullable = false)
    private LocalDateTime registradoEm;

    public AlteracaoOrcamentaria(ItemOrcamento item, BigDecimal valorAnterior, BigDecimal valorNovo,
                                 LocalDate dataVigencia, String motivo) {
        this.item = item;
        this.valorAnterior = valorAnterior;
        this.valorNovo = valorNovo;
        this.dataVigencia = dataVigencia;
        this.motivo = motivo;
        this.registradoEm = LocalDateTime.now();
    }
}
