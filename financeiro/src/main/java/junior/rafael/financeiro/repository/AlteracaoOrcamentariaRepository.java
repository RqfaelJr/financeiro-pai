package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.orcamento.AlteracaoOrcamentaria;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlteracaoOrcamentariaRepository extends JpaRepository<AlteracaoOrcamentaria, Long> {

    List<AlteracaoOrcamentaria> findByItemExercicioOrderByRegistradoEmDescIdDesc(int exercicio);
}
