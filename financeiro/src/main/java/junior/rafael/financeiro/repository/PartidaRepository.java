package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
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
import java.util.Set;

public interface PartidaRepository extends JpaRepository<Partida, Long> {

    boolean existsByConta(Conta conta);

    @Query("""
            select coalesce(sum(p.valor), 0) from Partida p
            where p.natureza = :debito and p.lancamento.data between :inicio and :fim
            """)
    BigDecimal somaDebitos(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                           @Param("debito") Natureza debito);

    /**
     * Efeito na conta banco (débitos − créditos) dos lançamentos do período que também movimentam a conta de receita:
     * o PIX da Marisa lançado em 1.1.1.01 contra 4.1.1.02, já líquido de estornos.
     */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then p.valor else -p.valor end), 0) from Partida p
            where p.conta.codigo = :banco and p.lancamento.data between :inicio and :fim
              and exists (select q from Partida q where q.lancamento = p.lancamento and q.conta.codigo = :receita)
            """)
    BigDecimal efeitoNoBancoContraReceita(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                                          @Param("banco") String banco, @Param("receita") String receita,
                                          @Param("debito") Natureza debito);

    /** Ids das contas com alguma partida: não podem ser excluídas, só inativadas (Manual, Anexo I, A1.3 item 5). */
    @Query("select distinct p.conta.id from Partida p")
    Set<Long> idsDeContasMovimentadas();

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

    /** Caixa livre (1.1.1.x) no início do mês: tudo antes dele mais a abertura, que é datada no próprio mês. */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then p.valor else -p.valor end), 0)
            from Partida p
            where p.conta.codigo like '1.1.1.%'
              and (p.lancamento.data < :inicio or (p.lancamento.origem = :abertura and p.lancamento.data <= :fim))
            """)
    BigDecimal caixaLivreNoInicio(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                                  @Param("abertura") OrigemLancamento abertura, @Param("debito") Natureza debito);

    /**
     * [código, natureza, soma] das receitas, despesas e aportes (classes 4, 3 e 1.2) realizados no período, sem as
     * contas do VA, sem a abertura e sem os pagamentos de parcela (nem seus estornos), que contam por contrato.
     */
    @Query("""
            select p.conta.codigo, p.natureza, sum(p.valor)
            from Partida p join p.lancamento l left join l.estornoDe o
            where l.data between :inicio and :fim
              and l.origem not in :excluidas
              and (o is null or o.origem <> :parcela)
              and (p.conta.codigo like '3.%' or p.conta.codigo like '4.%' or p.conta.codigo like '1.2.%')
              and (p.conta.regime is null or p.conta.regime <> :va)
            group by p.conta.codigo, p.natureza
            """)
    List<Object[]> realizadoPorConta(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                                     @Param("excluidas") Collection<OrigemLancamento> excluidas,
                                     @Param("parcela") OrigemLancamento parcela, @Param("va") Regime va);

    /** [id do contrato, valor pago (amortização + juros)] das parcelas pagas no período e não estornadas. */
    @Query("""
            select pc.contrato.id, sum(p.valor)
            from Partida p, Partida pc
            where pc.lancamento = p.lancamento and pc.contrato is not null
              and p.natureza = :debito
              and p.lancamento.origem = :parcela
              and p.lancamento.data between :inicio and :fim
              and not exists (select e from Lancamento e where e.estornoDe = p.lancamento)
            group by pc.contrato.id
            """)
    List<Object[]> parcelasPagasPorContrato(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                                            @Param("parcela") OrigemLancamento parcela, @Param("debito") Natureza debito);

    /** Partidas dos lançamentos do período, com lançamento, conta, estornado e contrato, agrupáveis por lançamento. */
    @Query("""
            select p from Partida p
            join fetch p.lancamento l
            join fetch p.conta c
            left join fetch l.estornoDe
            left join fetch p.contrato
            where l.data between :inicio and :fim
              and l.titularidade in :titularidades
            order by l.id, p.id
            """)
    List<Partida> doPeriodo(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                            @Param("titularidades") Collection<Titularidade> titularidades);

    /** Caixa (1.1.1.x) no início do período: tudo antes dele mais a abertura, que é datada no próprio período. */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then p.valor else -p.valor end), 0)
            from Partida p
            where p.conta.codigo like '1.1.1.%'
              and p.lancamento.titularidade in :titularidades
              and (p.lancamento.data < :inicio or (p.lancamento.origem = :abertura and p.lancamento.data <= :fim))
            """)
    BigDecimal caixaNoInicio(@Param("inicio") LocalDate inicio, @Param("fim") LocalDate fim,
                             @Param("titularidades") Collection<Titularidade> titularidades,
                             @Param("abertura") OrigemLancamento abertura, @Param("debito") Natureza debito);

    /** Caixa (1.1.1.x) no fim do dia. */
    @Query("""
            select coalesce(sum(case when p.natureza = :debito then p.valor else -p.valor end), 0)
            from Partida p
            where p.conta.codigo like '1.1.1.%'
              and p.lancamento.titularidade in :titularidades
              and p.lancamento.data <= :ate
            """)
    BigDecimal caixaAte(@Param("ate") LocalDate ate, @Param("titularidades") Collection<Titularidade> titularidades,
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
