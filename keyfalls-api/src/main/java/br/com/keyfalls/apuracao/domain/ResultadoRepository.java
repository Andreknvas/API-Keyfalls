package br.com.keyfalls.apuracao.domain;

import br.com.keyfalls.shared.domain.CargoId;
import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.ResultadoId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ResultadoRepository extends JpaRepository<Resultado, UUID> {

    Optional<Resultado> findByInscricaoId(UUID inscricaoId);

    List<Resultado> findByConcursoIdAndCargoId(UUID concursoId, UUID cargoId);

    default void salvar(Resultado resultado) {
        findByInscricaoId(resultado.inscricaoId().valor()).ifPresent(existente -> {
            if (!existente.getId().equals(resultado.getId())) {
                delete(existente);
                flush();
            }
        });
        saveAndFlush(resultado);
    }

    default void salvarTodos(List<Resultado> resultados) {
        for (Resultado r : resultados) {
            salvar(r);
        }
    }

    default Optional<Resultado> buscarPorId(ResultadoId id) {
        return findById(id.valor());
    }

    default Optional<Resultado> buscarPorInscricao(InscricaoId inscricaoId) {
        return findByInscricaoId(inscricaoId.valor());
    }

    default List<Resultado> listarPorConcursoECargo(ConcursoId concursoId, CargoId cargoId) {
        return findByConcursoIdAndCargoId(concursoId.valor(), cargoId.valor());
    }
}
