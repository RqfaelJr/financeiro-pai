package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.orcamento.PremissaProjecao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface PremissaProjecaoRepository extends JpaRepository<PremissaProjecao, Long> {

    Optional<PremissaProjecao> findByExercicio(int exercicio);
}
