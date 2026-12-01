package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Partida;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;

public interface PartidaRepository extends JpaRepository<Partida, Long> {

    boolean existsByConta(Conta conta);

    /** Σ débitos − Σ créditos da conta e de todas as contas abaixo dela, até a data. */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then p.valor else -p.valor end), 0)
            from Partida p
            where (p.conta.codigo = :codigo or p.conta.codigo like :prefixo)
              and p.lancamento.data <= :ate
            """)
    BigDecimal debitosMenosCreditos(@Param("codigo") String codigo, @Param("prefixo") String prefixo,
                                    @Param("debito") Natureza debito, @Param("ate") LocalDate ate);

    /** Σ créditos − Σ débitos das partidas vinculadas ao contrato. */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then -p.valor else p.valor end), 0)
            from Partida p
            where p.contrato = :contrato
            """)
    BigDecimal creditosMenosDebitos(@Param("contrato") ContratoPassivo contrato, @Param("debito") Natureza debito);
}
