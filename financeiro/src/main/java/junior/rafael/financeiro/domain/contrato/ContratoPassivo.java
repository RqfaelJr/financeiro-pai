package junior.rafael.financeiro.domain.contrato;

import jakarta.persistence.*;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Contrato do inventário de dívidas (Método Avalanche). O saldo devedor é informado uma única vez
 * (saldoDevedorInicial) e depois sai das partidas vinculadas ao contrato.
 */
@Entity
@Check(constraints = "saldo_devedor_inicial >= 0 and taxa_mensal >= 0 and parcelasavencer >= 0")
@Getter
@Setter
@NoArgsConstructor
public class ContratoPassivo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String credor;

    private String numeroContrato;

    @ManyToOne(optional = false)
    @JoinColumn(name = "conta_id")
    private Conta conta;

    /** Conta em que o saldo devedor inicial entra na abertura; não muda com a reclassificação. */
    @Setter(AccessLevel.NONE)
    @ManyToOne(optional = false)
    @JoinColumn(name = "conta_inicial_id", updatable = false)
    private Conta contaInicial;

    /** id do contrato no pacote de carga (ex.: DIV-01), chave da reimportação. */
    @Column(unique = true)
    private String idExterno;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Titularidade titularidade;

    @Column(precision = 15, scale = 2)
    private BigDecimal valorOriginal;

    @Setter(AccessLevel.NONE)
    @Column(nullable = false, precision = 15, scale = 2, updatable = false)
    private BigDecimal saldoDevedorInicial;

    @Column(precision = 15, scale = 2)
    private BigDecimal valorParcela;

    private Integer parcelasAVencer;

    /** Custo efetivo mensal em % a.m. (ex.: 6.81). */
    @Column(precision = 7, scale = 4)
    private BigDecimal taxaMensal;

    private LocalDate inicioCarencia;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusContrato status;

    private LocalDate dataContratacao;

    private String justificativaNorma1;

    /** Parcela descontada no contracheque (consignado): o pagamento credita 1.1.3.01, não o banco. */
    @Column(nullable = false)
    private boolean descontoEmFolha;

    public ContratoPassivo(BigDecimal saldoDevedorInicial, Conta conta) {
        this.saldoDevedorInicial = saldoDevedorInicial;
        this.conta = conta;
        this.contaInicial = conta;
    }

    /** Conta como ativo para o Avalanche: ATIVO, ou em carência cujo início já chegou. */
    public boolean ativoEm(LocalDate referencia) {
        return status == StatusContrato.ATIVO
                || (status == StatusContrato.CARENCIA_FUTURA && inicioCarencia != null && !inicioCarencia.isAfter(referencia));
    }
}
