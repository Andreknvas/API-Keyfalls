package br.com.keyfalls.logistica.application;

import br.com.keyfalls.logistica.domain.AlocadorDeSalas.CandidatoHomologadoParaAlocacao;
import br.com.keyfalls.shared.domain.ConcursoId;
import java.util.List;

public interface ConsultaCandidatosHomologadosPort {

    List<CandidatoHomologadoParaAlocacao> listarHomologadosPendentesDeAlocacao(ConcursoId concursoId);
}
