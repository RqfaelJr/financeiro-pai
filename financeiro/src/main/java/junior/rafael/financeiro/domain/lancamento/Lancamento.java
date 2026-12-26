package junior.rafael.financeiro.domain.lancamento;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Cabeçalho de um lançamento em partidas dobradas. A data é sempre a de competência;
 * o efeito de caixa sai das partidas em contas de disponibilidade.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class Lancamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate data;

    private String historico;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Titularidade titularidade;

    private String categoria;

    @Column(unique = true)
    private String idExterno;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OrigemLancamento origem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estorno_de_id")
    private Lancamento estornoDe;

    /** Conferido com o extrato (Norma 5, revisão semanal); nulo = pendente de conciliação. Não muda o contábil. */
    private LocalDateTime conciliadoEm;

    /** O estorno deste lançamento, se houver (no máximo um). */
    @OneToMany(mappedBy = "estornoDe")
    private List<Lancamento> estornos = new ArrayList<>();

    @OneToMany(mappedBy = "lancamento", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<Partida> partidas = new ArrayList<>();

    public void adicionarPartida(Partida partida) {
        partida.setLancamento(this);
        partidas.add(partida);
    }

    public void substituirPartidas(List<Partida> novas) {
        partidas.clear();
        novas.forEach(this::adicionarPartida);
    }

    public BigDecimal totalDebitos() {
        return total(Natureza.D);
    }

    public BigDecimal totalCreditos() {
        return total(Natureza.C);
    }

    private BigDecimal total(Natureza natureza) {
        return partidas.stream()
                .filter(p -> p.getNatureza() == natureza)
                .map(Partida::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
