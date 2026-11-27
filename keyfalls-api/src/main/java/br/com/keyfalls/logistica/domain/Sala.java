package br.com.keyfalls.logistica.domain;

import br.com.keyfalls.shared.domain.CargoId;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import br.com.keyfalls.shared.domain.SalaId;
import br.com.keyfalls.shared.domain.exception.CapacidadeSalaExcedidaException;
import br.com.keyfalls.shared.domain.exception.CargoIncompativelNaSalaException;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "salas")
public class Sala {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Version
    @Column(name = "versao", nullable = false)
    private Long versao;

    @Column(name = "identificacao", nullable = false, length = 60)
    private String identificacao;

    @Column(name = "capacidade_maxima", nullable = false)
    private int capacidadeMaxima;

    @Column(name = "vagas_ocupadas", nullable = false)
    private int vagasOcupadas;

    @Column(name = "cargo_atendido_id", nullable = false)
    private UUID cargoAtendido;

    @Embedded
    private Fiscal fiscal;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "sala_inscricoes_alocadas", joinColumns = @JoinColumn(name = "sala_id"))
    @Column(name = "inscricao_id", nullable = false)
    private List<UUID> inscricoesAlocadas = new ArrayList<>();

    protected Sala() {
    }

    public Sala(SalaId id, String identificacao, int capacidadeMaxima, CargoId cargoAtendido, Fiscal fiscal) {
        this.id = Objects.requireNonNull(id, "SalaId obrigatorio.").valor();
        if (identificacao == null || identificacao.isBlank()) {
            throw new RegraDeNegocioException("Identificacao da sala obrigatoria.");
        }
        if (capacidadeMaxima <= 0) {
            throw new RegraDeNegocioException("Capacidade maxima da sala deve ser maior que zero.");
        }
        this.cargoAtendido = Objects.requireNonNull(cargoAtendido, "Cargo atendido pela sala obrigatorio.").valor();
        this.fiscal = Objects.requireNonNull(fiscal, "Fiscal responsavel pela sala obrigatorio.");
        this.identificacao = identificacao.trim();
        this.capacidadeMaxima = capacidadeMaxima;
        this.vagasOcupadas = 0;
        this.inscricoesAlocadas = new ArrayList<>();
    }

    public void reservarVagaParaCandidato(InscricaoId inscricaoId, CargoId cargoCandidato) {
        Objects.requireNonNull(inscricaoId, "InscricaoId obrigatorio.");
        Objects.requireNonNull(cargoCandidato, "CargoId do candidato obrigatorio.");

        if (!this.cargoAtendido.equals(cargoCandidato.valor())) {
            throw new CargoIncompativelNaSalaException(
                "Violacao de homogeneidade de sala: a sala '%s' atende exclusivamente o cargo %s."
                    .formatted(identificacao, cargoAtendido)
            );
        }
        if (inscricoesAlocadas.contains(inscricaoId.valor())) {
            throw new RegraDeNegocioException("A inscricao informada ja esta alocada nesta sala.");
        }
        if (vagasOcupadas >= capacidadeMaxima || inscricoesAlocadas.size() >= capacidadeMaxima) {
            throw new CapacidadeSalaExcedidaException(
                "Capacidade maxima (%d) atingida na sala '%s'.".formatted(capacidadeMaxima, identificacao)
            );
        }
        inscricoesAlocadas.add(inscricaoId.valor());
        this.vagasOcupadas = inscricoesAlocadas.size();
    }

    public void ocuparUmaVaga() {
        if (vagasOcupadas >= capacidadeMaxima) {
            throw new CapacidadeSalaExcedidaException(
                "Capacidade maxima (%d) atingida na sala '%s'.".formatted(capacidadeMaxima, identificacao)
            );
        }
        this.vagasOcupadas++;
    }

    void substituirFiscal(Fiscal novoFiscal) {
        this.fiscal = Objects.requireNonNull(novoFiscal, "Novo fiscal obrigatorio.");
    }

    public boolean possuiVagaParaCargo(CargoId cargoCandidato) {
        return this.cargoAtendido.equals(cargoCandidato.valor()) && vagasDisponiveis() > 0;
    }

    public int vagasDisponiveis() {
        return capacidadeMaxima - Math.max(vagasOcupadas, inscricoesAlocadas.size());
    }

    public SalaId id() {
        return new SalaId(id);
    }

    public UUID getId() {
        return id;
    }

    public Long getVersao() {
        return versao;
    }

    public String identificacao() {
        return identificacao;
    }

    public int capacidadeMaxima() {
        return capacidadeMaxima;
    }

    public int getVagasOcupadas() {
        return vagasOcupadas;
    }

    public CargoId cargoAtendido() {
        return new CargoId(cargoAtendido);
    }

    public Fiscal fiscal() {
        return fiscal;
    }

    public List<InscricaoId> inscricoesAlocadas() {
        return Collections.unmodifiableList(
            inscricoesAlocadas.stream().map(InscricaoId::new).toList()
        );
    }
}
