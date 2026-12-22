package junior.rafael.financeiro.domain.periodo;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Registro de cada fechamento e reabertura de mês; a reabertura guarda a justificativa e o fechamento, o protocolo de
 * auditoria (SCF-AAAA-MM-XXXXXX), que vai também no Pacote de Auditoria.
 */
@Entity
@Getter
@NoArgsConstructor
public class HistoricoPeriodo {

    public enum Acao { FECHAMENTO, REABERTURA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate competencia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Acao acao;

    @Column(length = 1000)
    private String justificativa;

    @Column(nullable = false)
    private LocalDateTime registradoEm;

    @Column(unique = true, length = 20)
    private String protocolo;

    public HistoricoPeriodo(LocalDate competencia, Acao acao, String justificativa) {
        this(competencia, acao, justificativa, null);
    }

    public HistoricoPeriodo(LocalDate competencia, Acao acao, String justificativa, String protocolo) {
        this.competencia = competencia;
        this.acao = acao;
        this.justificativa = justificativa;
        this.protocolo = protocolo;
        this.registradoEm = LocalDateTime.now();
    }
}
