package br.com.keyfalls.recurso.domain;

import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.QuestaoId;
import br.com.keyfalls.shared.domain.RecursoId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecursoRepository extends JpaRepository<Recurso, UUID> {

    List<Recurso> findByQuestaoIdOrderByProtocoladoEmAsc(UUID questaoId);

    List<Recurso> findByConcursoIdOrderByProtocoladoEmAsc(UUID concursoId);

    long countByConcursoIdAndDecisaoIsNull(UUID concursoId);

    boolean existsByConcursoIdAndDecisaoIsNull(UUID concursoId);

    default void salvar(Recurso recurso) {
        save(recurso);
    }

    default Optional<Recurso> buscarPorId(RecursoId id) {
        return findById(id.valor());
    }

    default List<Recurso> listarPorQuestao(QuestaoId questaoId) {
        return findByQuestaoIdOrderByProtocoladoEmAsc(questaoId.valor());
    }

    default List<Recurso> listarPorConcurso(ConcursoId concursoId) {
        return findByConcursoIdOrderByProtocoladoEmAsc(concursoId.valor());
    }

    default long contarPendentesPorConcurso(ConcursoId concursoId) {
        return countByConcursoIdAndDecisaoIsNull(concursoId.valor());
    }
}
