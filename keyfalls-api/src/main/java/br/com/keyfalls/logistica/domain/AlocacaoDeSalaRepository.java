package br.com.keyfalls.logistica.domain;

import br.com.keyfalls.shared.domain.AlocacaoDeSalaId;
import br.com.keyfalls.shared.domain.InscricaoId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AlocacaoDeSalaRepository extends JpaRepository<AlocacaoDeSala, UUID> {

    Optional<AlocacaoDeSala> findByInscricaoId(UUID inscricaoId);

    default void salvar(AlocacaoDeSala alocacao) {
        saveAndFlush(alocacao);
    }

    default void salvarTodas(List<AlocacaoDeSala> alocacoes) {
        saveAllAndFlush(alocacoes);
    }

    default Optional<AlocacaoDeSala> buscarPorId(AlocacaoDeSalaId id) {
        return findById(id.valor());
    }

    default Optional<AlocacaoDeSala> buscarPorInscricao(InscricaoId inscricaoId) {
        return findByInscricaoId(inscricaoId.valor());
    }
}
