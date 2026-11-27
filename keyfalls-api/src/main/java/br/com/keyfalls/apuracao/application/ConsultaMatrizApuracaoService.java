package br.com.keyfalls.apuracao.application;

import br.com.keyfalls.apuracao.domain.CalculadoraDeNota;
import br.com.keyfalls.concurso.domain.Cargo;
import br.com.keyfalls.concurso.domain.Concurso;
import br.com.keyfalls.concurso.domain.ConcursoRepository;
import br.com.keyfalls.concurso.domain.Gabarito;
import br.com.keyfalls.concurso.domain.Prova;
import br.com.keyfalls.concurso.domain.Questao;
import br.com.keyfalls.identidade.domain.Candidato;
import br.com.keyfalls.identidade.domain.CandidatoRepository;
import br.com.keyfalls.inscricao.domain.Inscricao;
import br.com.keyfalls.inscricao.domain.InscricaoRepository;
import br.com.keyfalls.shared.application.event.EventoProcessadoRepository;
import br.com.keyfalls.shared.domain.Alternativa;
import br.com.keyfalls.shared.domain.CargoId;
import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.ProvaId;
import br.com.keyfalls.shared.domain.QuestaoId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class ConsultaMatrizApuracaoService
    implements ConsultaMatrizApuracaoPort, ControleAnulacaoProcessadaPort, EventoProcessadoRepository {

    private final ConcursoRepository concursoRepository;
    private final InscricaoRepository inscricaoRepository;
    private final CandidatoRepository candidatoRepository;
    private final Set<String> anulacoesProcessadas = ConcurrentHashMap.newKeySet();
    private final Set<String> eventosProcessados = ConcurrentHashMap.newKeySet();

    public ConsultaMatrizApuracaoService(
        ConcursoRepository concursoRepository,
        InscricaoRepository inscricaoRepository,
        CandidatoRepository candidatoRepository
    ) {
        this.concursoRepository = Objects.requireNonNull(concursoRepository);
        this.inscricaoRepository = Objects.requireNonNull(inscricaoRepository);
        this.candidatoRepository = Objects.requireNonNull(candidatoRepository);
    }

    @Override
    public ContextoRecalculoCargo obterContextoAtualizadoPorProva(ConcursoId concursoId, ProvaId provaId) {
        Concurso concurso = concursoRepository.buscarPorId(concursoId)
            .orElseThrow(() -> new RegraDeNegocioException("Concurso nao encontrado: " + concursoId.valor()));
        Prova provaAlvo = concurso.provas().stream()
            .filter(p -> p.id().equals(provaId))
            .findFirst()
            .orElseThrow(() -> new RegraDeNegocioException("Prova nao encontrada: " + provaId.valor()));
        return montarContextoCargo(concurso, provaAlvo.cargoId());
    }

    @Override
    public List<ContextoRecalculoCargo> listarContextosDoConcurso(ConcursoId concursoId) {
        Concurso concurso = concursoRepository.buscarPorId(concursoId)
            .orElseThrow(() -> new RegraDeNegocioException("Concurso nao encontrado: " + concursoId.valor()));
        return concurso.cargos().stream()
            .map(cargo -> montarContextoCargo(concurso, cargo.id()))
            .toList();
    }

    private ContextoRecalculoCargo montarContextoCargo(Concurso concurso, CargoId cargoId) {
        List<CalculadoraDeNota.MatrizGabaritoProva> matrizes = new ArrayList<>();
        for (Prova prova : concurso.provas()) {
            if (!prova.cargoId().equals(cargoId)) {
                continue;
            }
            Map<QuestaoId, Alternativa> gabaritoOficial = new LinkedHashMap<>();
            Set<QuestaoId> questoesAnuladas = new HashSet<>();
            Gabarito gabarito = prova.gabarito();
            for (Questao q : prova.questoes()) {
                Alternativa resp = (gabarito != null && gabarito.respostasOficiais().containsKey(q.id()))
                    ? gabarito.respostasOficiais().get(q.id())
                    : Alternativa.A;
                gabaritoOficial.put(q.id(), resp);
                if (q.isAnulada()) {
                    questoesAnuladas.add(q.id());
                }
            }
            if (!gabaritoOficial.isEmpty()) {
                matrizes.add(new CalculadoraDeNota.MatrizGabaritoProva(
                    prova.id(),
                    prova.peso(),
                    gabaritoOficial,
                    questoesAnuladas
                ));
            }
        }
        return new ContextoRecalculoCargo(cargoId, concurso.politicaAnulacaoQuestao(), matrizes);
    }

    @Override
    public Map<InscricaoId, MetadadosCandidatoInscricao> buscarMetadadosInscricoesDoConcurso(ConcursoId concursoId) {
        Map<InscricaoId, MetadadosCandidatoInscricao> mapa = new LinkedHashMap<>();
        List<Inscricao> inscricoes = inscricaoRepository.findByConcursoId(concursoId.valor());
        for (Inscricao i : inscricoes) {
            String nome = candidatoRepository.buscarPorId(i.candidatoId())
                .map(Candidato::nomeCompleto)
                .orElse("Candidato");
            mapa.put(i.id(), new MetadadosCandidatoInscricao(
                i.id(),
                i.candidatoId().valor(),
                i.numero().codigo(),
                nome,
                i.cargoId()
            ));
        }
        return mapa;
    }

    @Override
    public Optional<MetadadosCandidatoInscricao> buscarInscricaoDoCandidatoNoConcurso(UUID candidatoId, ConcursoId concursoId) {
        return inscricaoRepository.findByCandidatoIdAndConcursoId(candidatoId, concursoId.valor())
            .map(i -> {
                String nome = candidatoRepository.buscarPorId(i.candidatoId())
                    .map(Candidato::nomeCompleto)
                    .orElse("Candidato");
                return new MetadadosCandidatoInscricao(
                    i.id(),
                    i.candidatoId().valor(),
                    i.numero().codigo(),
                    nome,
                    i.cargoId()
                );
            });
    }

    @Override
    public Map<ProvaId, String> mapearDisciplinaPorProvaDoConcurso(ConcursoId concursoId) {
        Map<ProvaId, String> mapa = new LinkedHashMap<>();
        concursoRepository.buscarPorId(concursoId).ifPresent(concurso -> {
            for (Prova p : concurso.provas()) {
                mapa.put(p.id(), p.disciplina());
            }
        });
        return mapa;
    }

    @Override
    public ApuracaoUseCases.GabaritoVigenciaOutput consultarGabaritoVigenteDaProva(ProvaId provaId) {
        Concurso concurso = concursoRepository.buscarPorProvaId(provaId)
            .orElseThrow(() -> new RegraDeNegocioException("Prova nao encontrada para consulta de gabarito: " + provaId.valor()));
        Prova prova = concurso.provas().stream()
            .filter(p -> p.id().equals(provaId))
            .findFirst()
            .orElseThrow();
        Gabarito gabarito = prova.gabarito();
        boolean definitivo = gabarito != null && gabarito.isDefinitivo();
        List<ApuracaoUseCases.ItemGabaritoVigenciaOutput> itens = prova.questoes().stream()
            .map(q -> new ApuracaoUseCases.ItemGabaritoVigenciaOutput(
                q.numeroOrdem(),
                q.id().valor(),
                gabarito != null ? gabarito.respostasOficiais().get(q.id()) : null,
                q.isAnulada()
            ))
            .toList();
        return new ApuracaoUseCases.GabaritoVigenciaOutput(provaId.valor(), definitivo, itens);
    }

    @Override
    public boolean anulacaoJaAplicada(ProvaId provaId, QuestaoId questaoId) {
        return anulacoesProcessadas.contains(provaId.valor() + ":" + questaoId.valor());
    }

    @Override
    public void registrarAnulacaoAplicada(ProvaId provaId, QuestaoId questaoId, UUID eventIdOrigem, Instant aplicadoEm) {
        anulacoesProcessadas.add(provaId.valor() + ":" + questaoId.valor());
    }

    @Override
    public boolean jaFoiProcessado(UUID eventId, String nomeConsumidor) {
        return eventosProcessados.contains(eventId + ":" + nomeConsumidor);
    }

    @Override
    public void registrarProcessamento(UUID eventId, String nomeConsumidor, Instant processadoEm) {
        eventosProcessados.add(eventId + ":" + nomeConsumidor);
    }
}
