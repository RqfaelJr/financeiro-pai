package junior.rafael.financeiro.domain.periodo;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/** Mês contábil fechado (Manual 5.4, item 3): enquanto existir, ninguém lança, edita ou exclui nele. */
@Entity
@Getter
@NoArgsConstructor
public class PeriodoFechado {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 1º dia do mês fechado. */
    @Column(nullable = false, unique = true)
    private LocalDate competencia;

    @Column(nullable = false)
    private LocalDateTime fechadoEm;

    public PeriodoFechado(LocalDate competencia) {
        this.competencia = competencia;
        this.fechadoEm = LocalDateTime.now();
    }
}
