package br.com.keyfalls.logistica.domain;

import br.com.keyfalls.logistica.domain.event.SalaAlocada;
import br.com.keyfalls.shared.domain.AggregateRoot;
import br.com.keyfalls.shared.domain.AlocacaoDeSalaId;
import br.com.keyfalls.shared.domain.CargoId;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.LocalDeProvaId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import br.com.keyfalls.shared.domain.SalaId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "alocacoes_de_sala")
public class AlocacaoDeSala extends AggregateRoot<AlocacaoDeSalaId> {

    @Id
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "inscricao_id", nullable = false, unique = true)
    private UUID inscricaoId;

    @Column(name = "cargo_id", nullable = false)
    private UUID cargoId;

    @Column(name = "local_de_prova_id", nullable = false)
    private UUID localDeProvaId;

    @Column(name = "sala_id", nullable = false)
    private UUID salaId;

    @Column(name = "presente")
    private Boolean presente;

    @Column(name = "hash_assinatura")
    private String hashAssinatura;

    @Column(name = "documento_apresentado")
    private String documentoApresentado;

    @Column(name = "registrado_em")
    private Instant registradoEm;

    @Transient
    private ListaDePresenca listaDePresenca;

    protected AlocacaoDeSala() {
    }

    private AlocacaoDeSala(
        AlocacaoDeSalaId id,
        InscricaoId inscricaoId,
        CargoId cargoId,
        LocalDeProvaId localDeProvaId,
        SalaId salaId
    ) {
        this.id = Objects.requireNonNull(id, "AlocacaoDeSalaId obrigatorio.").valor();
        this.inscricaoId = Objects.requireNonNull(inscricaoId, "InscricaoId obrigatorio.").valor();
        this.cargoId = Objects.requireNonNull(cargoId, "CargoId obrigatorio.").valor();
        this.localDeProvaId = Objects.requireNonNull(localDeProvaId, "LocalDeProvaId obrigatorio.").valor();
        this.salaId = Objects.requireNonNull(salaId, "SalaId obrigatorio.").valor();
    }

    public static AlocacaoDeSala vincular(
        AlocacaoDeSalaId id,
        InscricaoId inscricaoId,
        CargoId cargoId,
        LocalDeProvaId localDeProvaId,
        SalaId salaId,
        Instant alocadoEm
    ) {
        AlocacaoDeSala alocacao = new AlocacaoDeSala(id, inscricaoId, cargoId, localDeProvaId, salaId);
        alocacao.registerEvent(SalaAlocada.novo(id, inscricaoId, cargoId, localDeProvaId, salaId, alocadoEm));
        return alocacao;
    }

    public static AlocacaoDeSala vincular(
        AlocacaoDeSalaId id,
        InscricaoId inscricaoId,
        CargoId cargoId,
        LocalDeProvaId localDeProvaId,
        SalaId salaId
    ) {
        return vincular(id, inscricaoId, cargoId, localDeProvaId, salaId, Instant.now());
    }

    public static AlocacaoDeSala reconstituir(
        AlocacaoDeSalaId id,
        InscricaoId inscricaoId,
        CargoId cargoId,
        LocalDeProvaId localDeProvaId,
        SalaId salaId,
        ListaDePresenca listaDePresenca
    ) {
        AlocacaoDeSala alocacao = new AlocacaoDeSala(id, inscricaoId, cargoId, localDeProvaId, salaId);
        alocacao.definirListaDePresencaInterna(listaDePresenca);
        return alocacao;
    }

    public void registrarPresencaAssinada(String hashAssinatura, String documentoApresentado, Instant horario) {
        exigirPresencaNaoRegistrada();
        definirListaDePresencaInterna(ListaDePresenca.assinada(hashAssinatura, documentoApresentado, horario));
    }

    public void registrarAusencia(Instant horarioFechamentoPortoes) {
        exigirPresencaNaoRegistrada();
        definirListaDePresencaInterna(ListaDePresenca.ausente(horarioFechamentoPortoes));
    }

    private void definirListaDePresencaInterna(ListaDePresenca lp) {
        this.listaDePresenca = lp;
        if (lp != null) {
            this.presente = lp.presente();
            this.hashAssinatura = lp.hashAssinaturaCandidato();
            this.documentoApresentado = lp.documentoApresentado();
            this.registradoEm = lp.registradoEm();
        } else {
            this.presente = null;
            this.hashAssinatura = null;
            this.documentoApresentado = null;
            this.registradoEm = null;
        }
    }

    private void exigirPresencaNaoRegistrada() {
        if (listaDePresenca() != null) {
            throw new RegraDeNegocioException("A lista de presenca ja foi registrada para esta alocacao.");
        }
    }

    @Override
    public AlocacaoDeSalaId id() {
        return new AlocacaoDeSalaId(id);
    }

    public UUID getId() {
        return id;
    }

    public InscricaoId inscricaoId() {
        return new InscricaoId(inscricaoId);
    }

    public CargoId cargoId() {
        return new CargoId(cargoId);
    }

    public LocalDeProvaId localDeProvaId() {
        return new LocalDeProvaId(localDeProvaId);
    }

    public SalaId salaId() {
        return new SalaId(salaId);
    }

    public ListaDePresenca listaDePresenca() {
        if (listaDePresenca == null && presente != null && registradoEm != null) {
            listaDePresenca = presente
                ? ListaDePresenca.assinada(hashAssinatura, documentoApresentado, registradoEm)
                : ListaDePresenca.ausente(registradoEm);
        }
        return listaDePresenca;
    }
}
