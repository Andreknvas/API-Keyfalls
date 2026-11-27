package br.com.keyfalls.logistica.domain;

import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.LocalDeProvaId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface LocalDeProvaRepository extends JpaRepository<LocalDeProva, UUID> {

    List<LocalDeProva> findByConcursoIdOrderByNomeInstituicaoAsc(UUID concursoId);

    default void salvar(LocalDeProva localDeProva) {
        saveAndFlush(localDeProva);
    }

    default Optional<LocalDeProva> buscarPorId(LocalDeProvaId id) {
        return findById(id.valor());
    }

    default List<LocalDeProva> listarPorConcurso(ConcursoId concursoId) {
        return findByConcursoIdOrderByNomeInstituicaoAsc(concursoId.valor());
    }
}
