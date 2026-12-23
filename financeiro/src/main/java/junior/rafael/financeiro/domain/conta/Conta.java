package junior.rafael.financeiro.domain.conta;

import jakarta.persistence.*;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Conta do Plano de Contas Familiar (máscara C.G.S.CC — ex.: 1.1.1.01).
 * A classe é o primeiro dígito do código. Só contas ANALITICA e ATIVA recebem partidas.
 */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class Conta {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 20)
    private String codigo;

    @Column(nullable = false)
    private String titulo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pai_id")
    private Conta pai;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private NaturezaConta natureza;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TipoConta tipo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ClassificacaoDfc classificacaoDfc;

    /** Informativo, usado pelo orçamento. */
    @Enumerated(EnumType.STRING)
    private Regime regime;

    /** Só pré-preenche a titularidade no formulário de lançamento; não tem efeito contábil. */
    @Enumerated(EnumType.STRING)
    private Titularidade titularidadeSugerida;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusConta status;

    /** Despesa variável (Norma 3, "Separação de Contas"): o que é lançado aqui consome o teto do mês. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean gastoVariavel;

    public int classe() {
        return Character.getNumericValue(codigo.charAt(0));
    }

    public boolean isLancavel() {
        return tipo == TipoConta.ANALITICA && status == StatusConta.ATIVA;
    }

    /** Passivo exigível (2.1 curto prazo, 2.2 longo prazo), com a dívida e os valores de terceiros: entra no BP. */
    public boolean isPassivoExigivel() {
        return codigo.startsWith("2.1.") || codigo.startsWith("2.2.");
    }

    /**
     * Valores de terceiros sob custódia (2.1.4.x, PCF v1.3): exigível sem contrato, espelho de 1.1.5.x. Fica fora do
     * orçamento e do Método Avalanche; no BF é recebimento/pagamento extraorçamentário.
     */
    public boolean isValoresDeTerceiros() {
        return codigo.startsWith("2.1.4.");
    }

    /** Dívida da família: passivo exigível com contratos (saldo de abertura vem do inventário de passivos). */
    public boolean isDividaContratual() {
        return isPassivoExigivel() && !isValoresDeTerceiros();
    }
}
