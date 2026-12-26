package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.importacao.RegistroImportacao;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RegistroImportacaoRepository extends JpaRepository<RegistroImportacao, Long> {

    List<RegistroImportacao> findAllByOrderByRegistradoEmDescIdDesc();
}
