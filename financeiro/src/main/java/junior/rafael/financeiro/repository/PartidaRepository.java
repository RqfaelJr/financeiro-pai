package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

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

    /** [codigo da conta, natureza, soma] das partidas no período, para os titulares informados. */
    @Query("""
            select p.conta.codigo, p.natureza, sum(p.valor)
            from Partida p
            where p.lancamento.data between :inicio and :fim
              and p.lancamento.titularidade in :titularidades
            group by p.conta.codigo, p.natureza
            """)
    List<Object[]> movimentos(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                              @Param("titularidades") Collection<Titularidade> titularidades);

    /** Partidas da conta (e das contas abaixo dela) no período, em ordem cronológica. */
    @Query("""
            select p from Partida p
            join fetch p.lancamento l
            join fetch p.conta c
            where (c.codigo = :codigo or c.codigo like :prefixo)
              and l.data between :inicio and :fim
              and l.titularidade in :titularidades
            order by l.data, l.id, p.id
            """)
    List<Partida> razao(@Param("codigo") String codigo, @Param("prefixo") String prefixo,
                        @Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                        @Param("titularidades") Collection<Titularidade> titularidades);

    /** Σ débitos − Σ créditos nas contas de gasto variável (Norma 3) no período; estornos já descontam. */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then p.valor else -p.valor end), 0)
            from Partida p
            where p.conta.gastoVariavel = true
              and p.lancamento.data between :inicio and :fim
            """)
    BigDecimal gastosVariaveis(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                               @Param("debito") Natureza debito);

    /** Σ créditos − Σ débitos das partidas vinculadas ao contrato. */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then -p.valor else p.valor end), 0)
            from Partida p
            where p.contrato = :contrato
            """)
    BigDecimal creditosMenosDebitos(@Param("contrato") ContratoPassivo contrato, @Param("debito") Natureza debito);

    /** Σ créditos − Σ débitos das partidas vinculadas ao contrato até a data, para os titulares informados. */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then -p.valor else p.valor end), 0)
            from Partida p
            where p.contrato = :contrato
              and p.lancamento.data <= :ate
              and p.lancamento.titularidade in :titularidades
            """)
    BigDecimal creditosMenosDebitosAte(@Param("contrato") ContratoPassivo contrato, @Param("debito") Natureza debito,
                                       @Param("ate") LocalDate ate, @Param("titularidades") Collection<Titularidade> titularidades);

    /** Parcelas do contrato pagas depois da data, sem as estornadas (para saber quantas ainda faltavam naquela data). */
    @Query("""
            select count(distinct p.lancamento)
            from Partida p
            where p.contrato = :contrato
              and p.lancamento.origem = :origem
              and p.lancamento.data > :data
              and not exists (select e from Lancamento e where e.estornoDe = p.lancamento)
            """)
    long lancamentosDepoisDe(@Param("contrato") ContratoPassivo contrato, @Param("origem") OrigemLancamento origem,
                             @Param("data") LocalDate data);
}
