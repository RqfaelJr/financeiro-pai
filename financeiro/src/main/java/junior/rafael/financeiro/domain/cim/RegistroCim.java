package junior.rafael.financeiro.domain.cim;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Uma linha do CIM (export_controle_mari_2027.csv) como chegou do FCCP (MGS v1.9, 4.4.1). Registro imutável: uma
 * reimportação com conteúdo diferente gera nova versão do mês, nunca UPDATE nem DELETE. Só o PIX efetivamente
 * transferido tem efeito contábil no SCF; saldos e repasse previsto ficam aqui apenas para conferência.
 */
@Entity
@Getter
@NoArgsConstructor
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"mesReferencia", "versao"}))
public class RegistroCim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 1º dia do mês de referência. */
    @Column(nullable = false)
    private LocalDate mesReferencia;

    /** 1 na primeira importação do mês; cada retificação do FCCP soma 1. */
    @Column(nullable = false)
    private int versao;

    private String modoCalculo;
    @Column(precision = 14, scale = 2)
    private BigDecimal saldoInicial;
    @Column(precision = 14, scale = 2)
    private BigDecimal receitaSalarioLiquido;
    @Column(precision = 14, scale = 2)
    private BigDecimal receitaExtras;
    @Column(precision = 14, scale = 2)
    private BigDecimal resgateReserva;
    @Column(precision = 14, scale = 2)
    private BigDecimal totalReceitas;
    @Column(precision = 14, scale = 2)
    private BigDecimal totalDespesasPessoais;
    @Column(precision = 14, scale = 2)
    private BigDecimal cotaMensal;
    @Column(precision = 14, scale = 2)
    private BigDecimal repassePrevisto;
    @Column(nullable = false, precision = 14, scale = 2)
    private BigDecimal pixEfetivamenteTransferido;
    @Column(precision = 14, scale = 2)
    private BigDecimal ajusteConciliacao;
    @Column(precision = 14, scale = 2)
    private BigDecimal saldoFinal;
    private String statusMes;
    private LocalDate dataFechamento;
    @Column(length = 1000)
    private String justificativaReabertura;

    /** A linha original do CSV, para auditoria. */
    @Column(nullable = false, length = 2000)
    private String linhaOriginal;

    @Column(nullable = false)
    private LocalDateTime importadoEm;

    public RegistroCim(LinhaCim l, int versao) {
        this.mesReferencia = l.mesReferencia();
        this.versao = versao;
        this.modoCalculo = l.modoCalculo();
        this.saldoInicial = l.saldoInicial();
        this.receitaSalarioLiquido = l.receitaSalarioLiquido();
        this.receitaExtras = l.receitaExtras();
        this.resgateReserva = l.resgateReserva();
        this.totalReceitas = l.totalReceitas();
        this.totalDespesasPessoais = l.totalDespesasPessoais();
        this.cotaMensal = l.cotaMensal();
        this.repassePrevisto = l.repassePrevisto();
        this.pixEfetivamenteTransferido = l.pixEfetivamenteTransferido();
        this.ajusteConciliacao = l.ajusteConciliacao();
        this.saldoFinal = l.saldoFinal();
        this.statusMes = l.statusMes();
        this.dataFechamento = l.dataFechamento();
        this.justificativaReabertura = l.justificativaReabertura();
        this.linhaOriginal = l.linhaOriginal();
        this.importadoEm = LocalDateTime.now();
    }
}
