package br.com.keyfalls.recurso.domain;

import br.com.keyfalls.concurso.domain.event.QuestaoAnulada;
import br.com.keyfalls.shared.domain.AggregateRoot;
import br.com.keyfalls.shared.domain.CandidatoId;
import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.ProvaId;
import br.com.keyfalls.shared.domain.QuestaoId;
import br.com.keyfalls.shared.domain.RecursoId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "recursos")
public class Recurso extends AggregateRoot<RecursoId> {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "concurso_id", nullable = false)
    private UUID concursoId;

    @Column(name = "prova_id", nullable = false)
    private UUID provaId;

    @Column(name = "questao_id", nullable = false)
    private UUID questaoId;

    @Column(name = "candidato_id", nullable = false)
    private UUID candidatoId;

    @Column(name = "fundamentacao", nullable = false, length = 4000)
    private String fundamentacao;

    @Column(name = "hash_agrupamento_argumentacao", nullable = false, length = 64)
    private String hashAgrupamentoArgumentacao;

    @Column(name = "protocolado_em", nullable = false)
    private Instant protocoladoEm;

    @Enumerated(EnumType.STRING)
    @Column(name = "decisao", length = 30)
    private DecisaoRecurso decisao;

    @Column(name = "parecer_banca", length = 4000)
    private String parecerBanca;

    @Column(name = "julgado_em")
    private Instant julgadoEm;

    @Version
    @Column(name = "versao", nullable = false)
    private Long versao;

    protected Recurso() {
    }

    private Recurso(
        RecursoId id,
        ConcursoId concursoId,
        ProvaId provaId,
        QuestaoId questaoId,
        CandidatoId candidatoId,
        String fundamentacao,
        Instant protocoladoEm
    ) {
        this.id = Objects.requireNonNull(id, "RecursoId obrigatorio.").valor();
        this.concursoId = Objects.requireNonNull(concursoId, "ConcursoId obrigatorio.").valor();
        this.provaId = Objects.requireNonNull(provaId, "ProvaId obrigatorio.").valor();
        this.questaoId = Objects.requireNonNull(questaoId, "QuestaoId obrigatorio.").valor();
        this.candidatoId = Objects.requireNonNull(candidatoId, "CandidatoId obrigatorio.").valor();
        if (fundamentacao == null || fundamentacao.trim().length() < 15) {
            throw new RegraDeNegocioException("A fundamentacao do recurso deve conter argumentacao minima de 15 caracteres.");
        }
        this.fundamentacao = fundamentacao.trim();
        this.hashAgrupamentoArgumentacao = ValidadorAberturaRecurso.gerarHashAgrupamentoArgumentacao(this.fundamentacao);
        this.protocoladoEm = Objects.requireNonNull(protocoladoEm, "Data/hora de protocolo do recurso obrigatoria.");
    }

    public static Recurso interpor(
        RecursoId id,
        ConcursoId concursoId,
        ProvaId provaId,
        QuestaoId questaoId,
        CandidatoId candidatoId,
        String fundamentacao,
        Instant protocoladoEm
    ) {
        return new Recurso(id, concursoId, provaId, questaoId, candidatoId, fundamentacao, protocoladoEm);
    }

    public static Recurso reconstituir(
        RecursoId id,
        ConcursoId concursoId,
        ProvaId provaId,
        QuestaoId questaoId,
        CandidatoId candidatoId,
        String fundamentacao,
        Instant protocoladoEm,
        DecisaoRecurso decisao,
        String parecerBanca,
        Instant julgadoEm
    ) {
        Recurso recurso = new Recurso(id, concursoId, provaId, questaoId, candidatoId, fundamentacao, protocoladoEm);
        recurso.decisao = decisao;
        recurso.parecerBanca = parecerBanca;
        recurso.julgadoEm = julgadoEm;
        return recurso;
    }

    public static Recurso interporValidandoEdital(
        RecursoId id,
        ConcursoId concursoId,
        ProvaId provaId,
        QuestaoId questaoId,
        CandidatoId candidatoId,
        ValidadorAberturaRecurso.ContextoAberturaRecurso contextoValidacao
    ) {
        Objects.requireNonNull(contextoValidacao, "Contexto de validacao de abertura do recurso obrigatorio.");
        ValidadorAberturaRecurso.validarOuRejeitar(contextoValidacao);
        return new Recurso(
            id, concursoId, provaId, questaoId, candidatoId,
            contextoValidacao.fundamentacao(), contextoValidacao.protocoladoEm()
        );
    }

    public void deferir(String parecerBanca, Instant julgadoEm) {
        validarJulgamentoPendente(parecerBanca, julgadoEm);
        this.decisao = DecisaoRecurso.DEFERIDO;
        this.parecerBanca = parecerBanca.trim();
        this.julgadoEm = julgadoEm;
    }

    /**
     * Deferimento que determina a anulacao da questao contestada, registrando
     * o evento QuestaoAnulada para coreografia assincrona com Concurso e Apuracao.
     */
    public void deferirComAnulacaoDeQuestao(String parecerBanca, Instant julgadoEm) {
        deferir(parecerBanca, julgadoEm);
        registerEvent(QuestaoAnulada.novo(
            concursoId(), provaId(), questaoId(), this.parecerBanca, julgadoEm
        ));
    }

    public void indeferir(String parecerBanca, Instant julgadoEm) {
        validarJulgamentoPendente(parecerBanca, julgadoEm);
        this.decisao = DecisaoRecurso.INDEFERIDO;
        this.parecerBanca = parecerBanca.trim();
        this.julgadoEm = julgadoEm;
    }

    public void registrarJulgamento(String decisao, String parecerBanca, Instant julgadoEm) {
        if ("DEFERIDO".equalsIgnoreCase(decisao)) {
            deferir(parecerBanca, julgadoEm);
        } else {
            indeferir(parecerBanca, julgadoEm);
        }
    }

    public boolean foiJulgado() {
        return this.decisao != null;
    }

    public boolean foiDeferido() {
        return this.decisao == DecisaoRecurso.DEFERIDO;
    }

    private void validarJulgamentoPendente(String parecer, Instant instanteJulgamento) {
        if (this.decisao != null) {
            throw new RegraDeNegocioException("Este recurso ja foi julgado anteriormente (" + this.decisao + ").");
        }
        if (parecer == null || parecer.isBlank()) {
            throw new RegraDeNegocioException("Parecer oficial da banca examinadora obrigatorio.");
        }
        Objects.requireNonNull(instanteJulgamento, "Data/hora de julgamento obrigatoria.");
    }

    @Override
    public RecursoId id() {
        return new RecursoId(id);
    }

    public UUID getId() {
        return id;
    }

    public ConcursoId concursoId() {
        return new ConcursoId(concursoId);
    }

    public ProvaId provaId() {
        return new ProvaId(provaId);
    }

    public QuestaoId questaoId() {
        return new QuestaoId(questaoId);
    }

    public CandidatoId candidatoId() {
        return new CandidatoId(candidatoId);
    }

    public String fundamentacao() {
        return fundamentacao;
    }

    public String hashAgrupamentoArgumentacao() {
        return hashAgrupamentoArgumentacao;
    }

    public Instant protocoladoEm() {
        return protocoladoEm;
    }

    public DecisaoRecurso decisao() {
        return decisao;
    }

    public String parecerBanca() {
        return parecerBanca;
    }

    public Instant julgadoEm() {
        return julgadoEm;
    }

    public Long getVersao() {
        return versao;
    }
}
