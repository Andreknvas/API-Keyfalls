package br.com.keyfalls.logistica.domain;

import br.com.keyfalls.shared.domain.AlocacaoDeSalaId;
import br.com.keyfalls.shared.domain.CargoId;
import br.com.keyfalls.shared.domain.Endereco;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

@Service //gerencia a classe automaticamente identificando que ali fica a lógica de negócio
public final class AlocadorDeSalas {
    private final EstrategiaProximidadeAlocacao estrategiaProximidade; //interface do Strategy (permite trocar a fórmula de distância)
    @Autowired
    public AlocadorDeSalas() {
        this(new BairroCidadeMatchingStrategy()); //prioriza mesmo bairro e cidade
    }

    public AlocadorDeSalas(EstrategiaProximidadeAlocacao estrategiaProximidade) {
        this.estrategiaProximidade = Objects.requireNonNull(
            estrategiaProximidade,
            "Estrategia de proximidade obrigatoria."
        );
    }

    //dados mínimos do candidato necessários para a alocação
    public record CandidatoHomologadoParaAlocacao(
        InscricaoId inscricaoId,
        CargoId cargoId,
        Endereco enderecoResidencial
    ) {
        public CandidatoHomologadoParaAlocacao {
            Objects.requireNonNull(inscricaoId, "InscricaoId obrigatorio para alocacao.");
            Objects.requireNonNull(cargoId, "CargoId obrigatorio para alocacao.");
            Objects.requireNonNull(enderecoResidencial, "Endereco do candidato obrigatorio para alocacao.");
        }
    }

    //metodo principal, recebe todos os candidatos aprovados e os locais cadastrados
    public List<AlocacaoDeSala> distribuirCandidatos(
        List<CandidatoHomologadoParaAlocacao> candidatosHomologados,
        List<LocalDeProva> locaisDisponiveis
    ) {
        Objects.requireNonNull(candidatosHomologados, "Lista de candidatos obrigatoria.");
        Objects.requireNonNull(locaisDisponiveis, "Lista de locais de prova obrigatoria.");
        List<AlocacaoDeSala> alocacoesGeradas = new ArrayList<>();
        
    for (CandidatoHomologadoParaAlocacao candidato : candidatosHomologados) {
            //1- Cria o critério de ordenação conforme o endereço do candidato
            Comparator<LocalDeProva> porProximidade =
                estrategiaProximidade.comparadorDeProximidadePara(candidato.enderecoResidencial());
            //2- Ve escolas com vaga para o cargo e escolhe a mais próxima (.min)
            LocalDeProva localEscolhido = locaisDisponiveis.stream()
                .filter(local -> local.encontrarPrimeiraSalaDisponivelParaCargo(candidato.cargoId()).isPresent()).min(porProximidade)
                .orElseThrow(() -> new RegraDeNegocioException("Nao ha sala disponivel com capacidade para o cargo %s (Inscricao: %s)." //se faltar vagas
                        .formatted(candidato.cargoId().valor(), candidato.inscricaoId().valor())
                ));

            //3- Pega a primeira sala livre
            Sala salaDisponivel = localEscolhido
                .encontrarPrimeiraSalaDisponivelParaCargo(candidato.cargoId())
                .orElseThrow();

            //4- Ocupa a vaga e atualiza a capacidade
            localEscolhido.alocarCandidatoEmSalaEspecifica(
                salaDisponivel.id(),
                candidato.inscricaoId(),
                candidato.cargoId()
            );

            //5- Gera o comprovante que foi realmente alocado
            AlocacaoDeSala alocacao = AlocacaoDeSala.vincular(
                AlocacaoDeSalaId.novo(),
                candidato.inscricaoId(),
                candidato.cargoId(),
                localEscolhido.id(),
                salaDisponivel.id()
            );
            alocacoesGeradas.add(alocacao);
        }

        return Collections.unmodifiableList(alocacoesGeradas); //retorna a lista final alterada protegida
    }
}
