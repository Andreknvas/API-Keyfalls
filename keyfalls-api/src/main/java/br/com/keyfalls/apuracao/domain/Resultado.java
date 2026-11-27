package br.com.keyfalls.apuracao.domain;

import br.com.keyfalls.shared.domain.AggregateRoot;
import br.com.keyfalls.shared.domain.CargoId;
import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.Percentual;
import br.com.keyfalls.shared.domain.Peso;
import br.com.keyfalls.shared.domain.ProvaId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import br.com.keyfalls.shared.domain.ResultadoId;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "resultados")
public class Resultado extends AggregateRoot<ResultadoId> {

    @Embeddable
    public static class NotaProvaPersistida {

        @Column(name = "prova_id", nullable = false)
        private UUID provaId;

        @Column(name = "peso", nullable = false, precision = 10, scale = 2)
        private BigDecimal peso;

        @Column(name = "acertos", nullable = false)
        private int acertos;

        @Column(name = "erros", nullable = false)
        private int erros;

        @Column(name = "total_questoes_consideradas", nullable = false)
        private int totalQuestoesConsideradas;

        protected NotaProvaPersistida() {
        }

        public NotaProvaPersistida(NotaProva np) {
            this.provaId = np.provaId().valor();
            this.peso = np.peso().valor();
            this.acertos = np.acertos();
            this.erros = np.erros();
            this.totalQuestoesConsideradas = np.totalQuestoesConsideradas();
        }

        public NotaProva toDomain() {
            return NotaProva.criar(
                new ProvaId(provaId),
                new Peso(peso),
                acertos,
                erros,
                totalQuestoesConsideradas
            );
        }
    }

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "inscricao_id", nullable = false, unique = true)
    private UUID inscricaoId;

    @Column(name = "concurso_id", nullable = false)
    private UUID concursoId;

    @Column(name = "cargo_id", nullable = false)
    private UUID cargoId;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "resultado_notas_prova", joinColumns = @JoinColumn(name = "resultado_id"))
    private List<NotaProvaPersistida> notasPersistidas = new ArrayList<>();

    @Transient
    private List<NotaProva> notasPorProva;

    @Column(name = "nota_total_ponderada", nullable = false, precision = 10, scale = 2)
    private BigDecimal notaTotalPonderada;

    @Embedded
    @AttributeOverride(name = "valor", column = @Column(name = "percentual_total_ponderado", nullable = false, precision = 10, scale = 2))
    private Percentual percentualTotalPonderado;

    @Column(name = "total_acertos", nullable = false)
    private int totalAcertos;

    @Column(name = "total_erros", nullable = false)
    private int totalErros;

    @Enumerated(EnumType.STRING)
    @Column(name = "situacao", nullable = false, length = 30)
    private SituacaoResultado situacao;

    protected Resultado() {
    }

    private Resultado(
        ResultadoId id,
        InscricaoId inscricaoId,
        ConcursoId concursoId,
        CargoId cargoId,
        List<NotaProva> notasPorProva,
        BigDecimal notaTotalPonderada,
        Percentual percentualTotalPonderado,
        int totalAcertos,
        int totalErros,
        SituacaoResultado situacao
    ) {
        this.id = Objects.requireNonNull(id, "ResultadoId obrigatorio.").valor();
        this.inscricaoId = Objects.requireNonNull(inscricaoId, "InscricaoId obrigatorio.").valor();
        this.concursoId = Objects.requireNonNull(concursoId, "ConcursoId obrigatorio.").valor();
        this.cargoId = Objects.requireNonNull(cargoId, "CargoId obrigatorio.").valor();
        this.notasPorProva = Collections.unmodifiableList(List.copyOf(notasPorProva));
        this.notasPersistidas = new ArrayList<>(notasPorProva.stream().map(NotaProvaPersistida::new).toList());
        this.notaTotalPonderada = notaTotalPonderada;
        this.percentualTotalPonderado = percentualTotalPonderado;
        this.totalAcertos = totalAcertos;
        this.totalErros = totalErros;
        this.situacao = situacao;
    }

    public static Resultado consolidar(
        ResultadoId id,
        InscricaoId inscricaoId,
        ConcursoId concursoId,
        CargoId cargoId,
        List<NotaProva> notasPorProva
    ) {
        Objects.requireNonNull(notasPorProva, "Lista de notas por prova obrigatoria.");
        if (notasPorProva.isEmpty()) {
            throw new RegraDeNegocioException("O resultado deve consolidar ao menos uma prova.");
        }

        BigDecimal somaNotasVezesPeso = BigDecimal.ZERO;
        BigDecimal somaPesos = BigDecimal.ZERO;
        int somaAcertos = 0;
        int somaErros = 0;
        boolean aprovadoEmTodasAsProvas = true;

        for (NotaProva nota : notasPorProva) {
            Objects.requireNonNull(nota, "NotaProva nao pode ser nula.");
            somaNotasVezesPeso = somaNotasVezesPeso.add(
                nota.notaExataParaPonderacao().multiply(nota.peso().valor())
            );
            somaPesos = somaPesos.add(nota.peso().valor());
            somaAcertos += nota.acertos();
            somaErros += nota.erros();

            if (!nota.atingiuMinimoIndividual()) {
                aprovadoEmTodasAsProvas = false;
            }
        }

        BigDecimal mediaPonderada = somaNotasVezesPeso.divide(somaPesos, 2, RoundingMode.HALF_UP);
        Percentual percentualPonderado = new Percentual(mediaPonderada);

        boolean atingiuCorteGlobal = percentualPonderado.atingiuMinimo(Percentual.SESSENTA_POR_CENTO);
        SituacaoResultado situacaoCalculada = (aprovadoEmTodasAsProvas && atingiuCorteGlobal)
            ? SituacaoResultado.CLASSIFICADO
            : SituacaoResultado.DESCLASSIFICADO;

        return new Resultado(
            id,
            inscricaoId,
            concursoId,
            cargoId,
            notasPorProva,
            mediaPonderada,
            percentualPonderado,
            somaAcertos,
            somaErros,
            situacaoCalculada
        );
    }

    public boolean estaClassificado() {
        return this.situacao == SituacaoResultado.CLASSIFICADO;
    }

    @Override
    public ResultadoId id() {
        return new ResultadoId(id);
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

    public CargoId cargoId() {
        return new CargoId(cargoId);
    }

    public List<NotaProva> notasPorProva() {
        if (notasPorProva == null) {
            notasPorProva = Collections.unmodifiableList(
                notasPersistidas.stream().map(NotaProvaPersistida::toDomain).toList()
            );
        }
        return notasPorProva;
    }

    public BigDecimal notaTotalPonderada() {
        return notaTotalPonderada;
    }

    public Percentual percentualTotalPonderado() {
        return percentualTotalPonderado;
    }

    public int totalAcertos() {
        return totalAcertos;
    }

    public int totalErros() {
        return totalErros;
    }

    public SituacaoResultado situacao() {
        return situacao;
    }
}
