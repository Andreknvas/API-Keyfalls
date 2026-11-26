package br.com.keyfalls.comunicacao.application;

import br.com.keyfalls.apuracao.domain.event.ResultadoFinalPublicado;
import br.com.keyfalls.comunicacao.domain.EnviadorEmailPort;
import br.com.keyfalls.comunicacao.domain.MensagemTransacional;
import br.com.keyfalls.identidade.domain.Candidato;
import br.com.keyfalls.identidade.domain.CandidatoRepository;
import br.com.keyfalls.inscricao.domain.Inscricao;
import br.com.keyfalls.inscricao.domain.InscricaoRepository;
import br.com.keyfalls.inscricao.domain.StatusInscricao;
import br.com.keyfalls.inscricao.domain.event.InscricaoRealizada;
import br.com.keyfalls.inscricao.domain.event.IsencaoJulgada;
import br.com.keyfalls.logistica.domain.LocalDeProva;
import br.com.keyfalls.logistica.domain.LocalDeProvaRepository;
import br.com.keyfalls.logistica.domain.Sala;
import br.com.keyfalls.logistica.domain.event.SalaAlocada;
import br.com.keyfalls.shared.application.event.EventoProcessadoRepository;
import br.com.keyfalls.shared.domain.CandidatoId;
import br.com.keyfalls.shared.domain.CargoId;
import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.LocalDeProvaId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import br.com.keyfalls.shared.domain.SalaId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/*-Observer Pattern via @EventListener e Slf4j
  -protegido por idempotencia. */

@Service //fica "ouvindo" eventos do sistema para disparar emails automaticamente
public class NotificacaoCandidatoEventHandler {

    private static final Logger log = LoggerFactory.getLogger(NotificacaoCandidatoEventHandler.class);

    //Identificadores de cada tipo de evento para não mandar emails repetidos
    private static final String CONSUMIDOR_ISENCAO = "comunicacao.isencao-julgada";
    private static final String CONSUMIDOR_INSCRICAO = "comunicacao.inscricao-realizada";
    private static final String CONSUMIDOR_SALA = "comunicacao.sala-alocada";
    private static final String CONSUMIDOR_RESULTADO_FINAL = "comunicacao.resultado-final";

    private final EnviadorEmailPort enviadorEmail; //autoexplicativo
    private final ConsultaDestinatarioPort consultaDestinatario; //puxa nome, email e dados da sala do candidato
    private final EventoProcessadoRepository eventoProcessadoRepository; //guarda histórico
    private final Clock clock;

    @Autowired
    public NotificacaoCandidatoEventHandler(
        CandidatoRepository candidatoRepository,
        InscricaoRepository inscricaoRepository,
        LocalDeProvaRepository localDeProvaRepository,
        EventoProcessadoRepository eventoProcessadoRepository,
        Clock clock
    ) {
        this(
            mensagem -> log.info( //simula o envio do email imprimindo no log do sistema
                "[SIMULACAO E-MAIL SLF4J] Para: {} | Assunto: {} | Texto: {}",
                mensagem.destinatario().endereco(),
                mensagem.assunto(),
                mensagem.corpo().replace("\n", " ")
            ),
            new ConsultaDestinatarioPort() { //adaptador: busca o candidato e retorna apenas nome e email
                @Override
                public DadosContatoCandidato buscarPorCandidatoId(CandidatoId candidatoId) {
                    Candidato c = candidatoRepository.buscarPorId(candidatoId)
                        .orElseThrow(() -> new RegraDeNegocioException("Candidato nao encontrado: " + candidatoId.valor()));
                    return new DadosContatoCandidato(c.nomeCompleto(), c.email());
                }

                @Override
                public DadosContatoCandidato buscarPorInscricaoId(InscricaoId inscricaoId) {
                    Inscricao insc = inscricaoRepository.buscarPorId(inscricaoId)
                    .orElseThrow(() -> new RegraDeNegocioException("Inscricao nao encontrada: " + inscricaoId.valor()));
                    return buscarPorCandidatoId(insc.candidatoId());
                }

                @Override
                public DadosLocalAlocado buscarDetalhesSala(LocalDeProvaId localDeProvaId, SalaId salaId) {
                    LocalDeProva local = localDeProvaRepository.buscarPorId(localDeProvaId)
                        .orElseThrow(() -> new RegraDeNegocioException("Local de prova nao encontrado: " + localDeProvaId.valor()));
                    Sala sala = local.buscarSala(salaId);
                    String endereco = local.endereco().logradouro() + ", " + local.endereco().numero()
                        + " - " + local.endereco().bairro() + " (" + local.endereco().cidade() + "/" + local.endereco().uf() + ")";
                    return new DadosLocalAlocado(local.nomeInstituicao(), sala.identificacao(), endereco);
                }

                @Override
                public List<DadosContatoCandidato> listarCandidatosHomologadosDoCargo(ConcursoId concursoId, CargoId cargoId) {
                    return inscricaoRepository.findAll().stream()
                        .filter(i -> i.concursoId().equals(concursoId)
                            && i.cargoId().equals(cargoId)
                            && i.status() == StatusInscricao.HOMOLOGADA)
                        .map(i -> buscarPorCandidatoId(i.candidatoId()))
                        .toList();
                }
            },
            eventoProcessadoRepository,
            clock
        );
    }

    public NotificacaoCandidatoEventHandler(
        EnviadorEmailPort enviadorEmail,
        ConsultaDestinatarioPort consultaDestinatario,
        EventoProcessadoRepository eventoProcessadoRepository,
        Clock clock
    ) {
        this.enviadorEmail = Objects.requireNonNull(enviadorEmail);
        this.consultaDestinatario = Objects.requireNonNull(consultaDestinatario);
        this.eventoProcessadoRepository = Objects.requireNonNull(eventoProcessadoRepository);
        this.clock = Objects.requireNonNull(clock);
    }

    @EventListener //dispara automaticamente quando uma isenção é julgada (mesma estrutura dos métodos abaixo)
    public void tratarIsencaoJulgada(IsencaoJulgada evento) {
        Objects.requireNonNull(evento, "Evento IsencaoJulgada obrigatorio.");
        if (eventoProcessadoRepository.jaFoiProcessado(evento.eventId(), CONSUMIDOR_ISENCAO)) {
            return;
        }

        var destinatario = consultaDestinatario.buscarPorCandidatoId(evento.candidatoId());
        String resultadoDecisao = evento.deferida() ? "DEFERIDO" : "INDEFERIDO";
        String assunto = "[KeyFalls] Resultado do Pedido de Isencao - Inscricao " + evento.numeroInscricao().codigo();
        String corpo = """
            Ola, %s.
            Seu pedido de isencao para a inscricao %s foi julgado como %s.
            Parecer/Motivo da Banca: %s
            """.formatted(
            destinatario.nomeCompleto(),
            evento.numeroInscricao().codigo(),
            resultadoDecisao,
            evento.motivoDecisao()
        );

        enviadorEmail.enviar(new MensagemTransacional(destinatario.email(), assunto, corpo));
        eventoProcessadoRepository.registrarProcessamento(evento.eventId(), CONSUMIDOR_ISENCAO, Instant.now(clock));
    }

    @EventListener //dispara automaticamente quando o candidato conclui a inscrição
    public void tratarInscricaoRealizada(InscricaoRealizada evento) {
        Objects.requireNonNull(evento, "Evento InscricaoRealizada obrigatorio.");
        if (eventoProcessadoRepository.jaFoiProcessado(evento.eventId(), CONSUMIDOR_INSCRICAO)) {
            return;
        }

        var destinatario = consultaDestinatario.buscarPorCandidatoId(evento.candidatoId());
        String assunto = "[KeyFalls] Inscricao Recebida - Protocolo " + evento.numeroInscricao().codigo();
        String corpo = "Ola, %s. Sua inscricao (%s) foi registrada com sucesso."
            .formatted(destinatario.nomeCompleto(), evento.numeroInscricao().codigo());

        enviadorEmail.enviar(new MensagemTransacional(destinatario.email(), assunto, corpo));
        eventoProcessadoRepository.registrarProcessamento(evento.eventId(), CONSUMIDOR_INSCRICAO, Instant.now(clock));
    }

    @EventListener //PRINCIPAL: reage assim que o AlocadorDeSalas define a sala do candidato
    public void tratarSalaAlocada(SalaAlocada evento) {
        Objects.requireNonNull(evento, "Evento SalaAlocada obrigatorio.");
        if (eventoProcessadoRepository.jaFoiProcessado(evento.eventId(), CONSUMIDOR_SALA)) { //impede mandar 2x (indempotÊncia)
            return;
        }

        var destinatario = consultaDestinatario.buscarPorInscricaoId(evento.inscricaoId()); //busca nome e email do candidato
        var local = consultaDestinatario.buscarDetalhesSala(evento.localDeProvaId(), evento.salaId()); //busca nome da escola, sala e endereço

        String assunto = "[KeyFalls] Cartao de Convocacao - Local e Sala de Prova";
        String corpo = "Ola, %s. Voce foi alocado em %s (Sala %s) - Endereco: %s." //
           .formatted(destinatario.nomeCompleto(), local.nomeInstituicao(), local.identificacaoSala(), local.enderecoFormatado());

        enviadorEmail.enviar(new MensagemTransacional(destinatario.email(), assunto, corpo)); //manda o email
        eventoProcessadoRepository.registrarProcessamento(evento.eventId(), CONSUMIDOR_SALA, Instant.now(clock)); //marca como concluído
    }

    @EventListener //dispara automaticamente quando o resultado final do concurso sai (envia em lote para todos os aprovados)
    public void tratarResultadoFinalPublicado(ResultadoFinalPublicado evento) {
        Objects.requireNonNull(evento, "Evento ResultadoFinalPublicado obrigatorio.");
        if (eventoProcessadoRepository.jaFoiProcessado(evento.eventId(), CONSUMIDOR_RESULTADO_FINAL)) {
            return;
        }

        List<ConsultaDestinatarioPort.DadosContatoCandidato> destinatarios =
            consultaDestinatario.listarCandidatosHomologadosDoCargo(evento.concursoId(), evento.cargoId());

        String assunto = "[KeyFalls] Resultado Final Publicado";
        for (var destinatario : destinatarios) {
            String corpo = "Ola, %s. O resultado final oficial do concurso foi publicado (%d classificados)."
                .formatted(destinatario.nomeCompleto(), evento.totalClassificadosHomologados());
            enviadorEmail.enviar(new MensagemTransacional(destinatario.email(), assunto, corpo));
        }

        eventoProcessadoRepository.registrarProcessamento(
            evento.eventId(), CONSUMIDOR_RESULTADO_FINAL, Instant.now(clock)
        );
    }
}
