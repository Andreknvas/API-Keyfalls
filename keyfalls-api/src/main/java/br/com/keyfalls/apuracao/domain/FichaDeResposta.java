package br.com.keyfalls.apuracao.domain;

import br.com.keyfalls.shared.domain.AggregateRoot;
import br.com.keyfalls.shared.domain.Alternativa;
import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.FichaDeRespostaId;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.ProvaId;
import br.com.keyfalls.shared.domain.QuestaoId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

@Entity
@Table(name = "fichas_de_resposta")
public class FichaDeResposta extends AggregateRoot<FichaDeRespostaId> {

    @Embeddable
    public static class MarcacaoPersistida {

        @Column(name = "prova_id", nullable = false)
        private UUID provaId;

        @Column(name = "questao_id", nullable = false)
        private UUID questaoId;

        @Enumerated(EnumType.STRING)
        @Column(name = "alternativa_marcada", length = 5)
        private Alternativa alternativa;

        protected MarcacaoPersistida() {
        }

        public MarcacaoPersistida(UUID provaId, UUID questaoId, Alternativa alternativa) {
            this.provaId = provaId;
            this.questaoId = questaoId;
            this.alternativa = alternativa;
        }
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "inscricao_id", nullable = false, unique = true)
    private UUID inscricaoId;

    @Column(name = "concurso_id", nullable = false)
    private UUID concursoId;

    @Column(name = "capturada_em", nullable = false)
    private Instant capturadaEm;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ficha_respostas_marcadas", joinColumns = @JoinColumn(name = "ficha_id"))
    private List<MarcacaoPersistida> marcacoesPersistidas = new ArrayList<>();

    @Transient
    private Map<ProvaId, Map<QuestaoId, Alternativa>> respostasPorProva;

    protected FichaDeResposta() {
    }

    private FichaDeResposta(
        FichaDeRespostaId id,
        InscricaoId inscricaoId,
        ConcursoId concursoId,
        Instant capturadaEm,
        Map<ProvaId, Map<QuestaoId, Alternativa>> respostasPorProva
    ) {
        this.id = Objects.requireNonNull(id, "FichaDeRespostaId obrigatorio.").valor();
        this.inscricaoId = Objects.requireNonNull(inscricaoId, "InscricaoId obrigatorio.").valor();
        this.concursoId = Objects.requireNonNull(concursoId, "ConcursoId obrigatorio.").valor();
        this.capturadaEm = Objects.requireNonNull(capturadaEm, "Data/hora de captura obrigatoria.");
        Objects.requireNonNull(respostasPorProva, "Mapa de respostas por prova obrigatorio.");
        if (respostasPorProva.isEmpty()) {
            throw new RegraDeNegocioException("A ficha de resposta deve conter marcacoes de ao menos uma prova.");
        }

        Map<ProvaId, Map<QuestaoId, Alternativa>> copiaExterna = new LinkedHashMap<>();
        List<MarcacaoPersistida> listaPersistida = new ArrayList<>();
        respostasPorProva.forEach((provaId, marcacoes) -> {
            Objects.requireNonNull(provaId, "ProvaId obrigatorio na ficha de resposta.");
            Objects.requireNonNull(marcacoes, "Mapa de marcacoes da prova obrigatorio.");
            Map<QuestaoId, Alternativa> copiaInterna = new LinkedHashMap<>();
            marcacoes.forEach((questaoId, alternativa) -> {
                Objects.requireNonNull(questaoId, "QuestaoId obrigatorio na marcacao.");
                copiaInterna.put(questaoId, alternativa);
                listaPersistida.add(new MarcacaoPersistida(provaId.valor(), questaoId.valor(), alternativa));
            });
            copiaExterna.put(provaId, Collections.unmodifiableMap(copiaInterna));
        });
        this.respostasPorProva = Collections.unmodifiableMap(copiaExterna);
        this.marcacoesPersistidas = listaPersistida;
    }

    public static FichaDeResposta capturar(
        FichaDeRespostaId id,
        InscricaoId inscricaoId,
        ConcursoId concursoId,
        Instant capturadaEm,
        Map<ProvaId, Map<QuestaoId, Alternativa>> respostasPorProva
    ) {
        return new FichaDeResposta(id, inscricaoId, concursoId, capturadaEm, respostasPorProva);
    }

    public Optional<Alternativa> respostaMarcada(ProvaId provaId, QuestaoId questaoId) {
        Map<QuestaoId, Alternativa> respostasDaProva = respostasPorProva().get(provaId);
        if (respostasDaProva == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(respostasDaProva.get(questaoId));
    }

    public boolean contemProva(ProvaId provaId) {
        return respostasPorProva().containsKey(provaId);
    }

    @Override
    public FichaDeRespostaId id() {
        return new FichaDeRespostaId(id);
    }

    public UUID getId() {
        return id;
    }

    public InscricaoId inscricaoId() {
        return new InscricaoId(inscricaoId);
    }

    public ConcursoId concursoId() {
        return new ConcursoId(concursoId);
    }

    public Instant capturadaEm() {
        return capturadaEm;
    }

    public Map<ProvaId, Map<QuestaoId, Alternativa>> respostasPorProva() {
        if (respostasPorProva == null) {
            Map<ProvaId, Map<QuestaoId, Alternativa>> temp = new LinkedHashMap<>();
            for (MarcacaoPersistida m : marcacoesPersistidas) {
                temp.computeIfAbsent(new ProvaId(m.provaId), k -> new LinkedHashMap<>())
                    .put(new QuestaoId(m.questaoId), m.alternativa);
            }
            Map<ProvaId, Map<QuestaoId, Alternativa>> imutavel = new LinkedHashMap<>();
            temp.forEach((k, v) -> imutavel.put(k, Collections.unmodifiableMap(v)));
            respostasPorProva = Collections.unmodifiableMap(imutavel);
        }
        return respostasPorProva;
    }
}
