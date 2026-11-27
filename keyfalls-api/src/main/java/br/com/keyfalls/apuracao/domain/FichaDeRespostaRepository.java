package br.com.keyfalls.apuracao.domain;

import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.FichaDeRespostaId;
import br.com.keyfalls.shared.domain.InscricaoId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface FichaDeRespostaRepository extends JpaRepository<FichaDeResposta, UUID> {

    Optional<FichaDeResposta> findByInscricaoId(UUID inscricaoId);

    List<FichaDeResposta> findByConcursoId(UUID concursoId);

    default void salvar(FichaDeResposta fichaDeResposta) {
        findByInscricaoId(fichaDeResposta.inscricaoId().valor()).ifPresent(existente -> {
            if (!existente.getId().equals(fichaDeResposta.getId())) {
                delete(existente);
                flush();
            }
        });
        saveAndFlush(fichaDeResposta);
    }

    default Optional<FichaDeResposta> buscarPorId(FichaDeRespostaId id) {
        return findById(id.valor());
    }

    default Optional<FichaDeResposta> buscarPorInscricao(InscricaoId inscricaoId) {
        return findByInscricaoId(inscricaoId.valor());
    }

    default List<FichaDeResposta> listarPorConcurso(ConcursoId concursoId) {
        return findByConcursoId(concursoId.valor());
    }
}
