package junior.rafael.financeiro.domain.importacao;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Histórico de importações / cargas (tela Importação / Exportação): uma linha por importação efetiva (não a prévia),
 * com formato, escopo, arquivo e resumo. Log append-only: nada é alterado nem apagado.
 */
@Entity
@Getter
@NoArgsConstructor
public class RegistroImportacao {

    public enum Formato { JSON, CSV, XLSX }

    public enum Status { CONCLUIDA, RECUSADA }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Formato formato;

    /** Módulos que a importação alcança (ex.: "Plano de Contas (41) · Contratos (11) · Saldos iniciais"). */
    @Column(nullable = false, length = 500)
    private String escopo;

    @Column(length = 255)
    private String nomeArquivo;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private Status status;

    @Column(nullable = false, length = 1000)
    private String resumo;

    @Column(nullable = false)
    private LocalDateTime registradoEm;

    public RegistroImportacao(Formato formato, String escopo, String nomeArquivo, Status status, String resumo) {
        this.formato = formato;
        this.escopo = escopo;
        this.nomeArquivo = nomeArquivo;
        this.status = status;
        this.resumo = resumo.length() > 1000 ? resumo.substring(0, 997) + "..." : resumo;
        this.registradoEm = LocalDateTime.now();
    }
}
