package junior.rafael.financeiro.domain.lancamento;

import jakarta.persistence.*;
import junior.rafael.financeiro.domain.conta.Conta;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

import java.math.BigDecimal;

/** Uma linha de débito ou crédito de um lançamento. */
@Entity
@Check(constraints = "valor > 0")
@Getter
@Setter
@NoArgsConstructor
public class Partida {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "lancamento_id")
    private Lancamento lancamento;

    @ManyToOne(optional = false)
    @JoinColumn(name = "conta_id")
    private Conta conta;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 1)
    private Natureza natureza;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valor;

    public Partida(Conta conta, Natureza natureza, BigDecimal valor) {
        this.conta = conta;
        this.natureza = natureza;
        this.valor = valor;
    }
}
