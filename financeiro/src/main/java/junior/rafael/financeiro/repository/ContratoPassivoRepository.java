package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ContratoPassivoRepository extends JpaRepository<ContratoPassivo, Long> {

    boolean existsByConta(Conta conta);

    Optional<ContratoPassivo> findByIdExterno(String idExterno);

    /** [conta inicial, Σ saldo devedor inicial] dos contratos do titular que entram na abertura. */
    @Query("""
            select c.contaInicial, sum(c.saldoDevedorInicial)
            from ContratoPassivo c
            where c.titularidade = :titularidade and c.saldoDevedorInicial <> 0
            group by c.contaInicial
            """)
    List<Object[]> saldosIniciaisPorConta(@Param("titularidade") Titularidade titularidade);
}
