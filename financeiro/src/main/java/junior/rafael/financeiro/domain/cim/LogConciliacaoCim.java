package junior.rafael.financeiro.domain.cim;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Log de auditoria/conciliação do CIM: cada importação registra o que fez com o mês (versão nova, lançamento do PIX)
 * e o resultado das conferências (a) PIX × 1.1.1.01, (b) repasse previsto × PIX e (c) continuidade dos saldos.
 * Só cresce: nada é alterado nem apagado.
 */
@Entity
@Getter
@NoArgsConstructor
public class LogConciliacaoCim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private LocalDate mesReferencia;

    @ManyToOne(fetch = FetchType.LAZY)
    private RegistroCim registro;

    /** VERSAO_NOVA, RETIFICACAO, SEM_ALTERACAO, LANCAMENTO_PIX, PIX_X_BANCO, REPASSE_X_PIX ou CONTINUIDADE. */
    @Column(nullable = false, length = 30)
    private String codigo;

    @Column(nullable = false)
    private boolean ok;

    @Column(nullable = false, length = 1000)
    private String mensagem;

    @Column(nullable = false)
    private LocalDateTime registradoEm;

    public LogConciliacaoCim(LocalDate mesReferencia, RegistroCim registro, String codigo, boolean ok, String mensagem) {
        this.mesReferencia = mesReferencia;
        this.registro = registro;
        this.codigo = codigo;
        this.ok = ok;
        this.mensagem = mensagem;
        this.registradoEm = LocalDateTime.now();
    }
}
