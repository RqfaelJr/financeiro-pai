package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ItemOrcamentoRepository extends JpaRepository<ItemOrcamento, Long> {

    boolean existsByConta(Conta conta);

    List<ItemOrcamento> findByExercicioOrderByContaCodigoAscIdAsc(int exercicio);

    Optional<ItemOrcamento> findByExercicioAndContaAndRubrica(int exercicio, Conta conta, String rubrica);
}
