package br.com.keyfalls;

import br.com.keyfalls.apuracao.application.ConsultaMatrizApuracaoPort;
import br.com.keyfalls.apuracao.application.ControleAnulacaoProcessadaPort;
import br.com.keyfalls.apuracao.application.FichaRespostaParserPort;
import br.com.keyfalls.apuracao.application.RecalculoPorQuestaoAnuladaHandler;
import br.com.keyfalls.apuracao.domain.CalculadoraDeNota;
import br.com.keyfalls.apuracao.domain.ClassificadorDeCandidatos;
import br.com.keyfalls.apuracao.domain.FichaDeResposta;
import br.com.keyfalls.apuracao.domain.FichaDeRespostaRepository;
import br.com.keyfalls.apuracao.domain.Resultado;
import br.com.keyfalls.apuracao.domain.ResultadoRepository;
import br.com.keyfalls.apuracao.domain.event.ResultadoRepublicado;
import br.com.keyfalls.apuracao.infrastructure.parser.CsvFichaParser;
import br.com.keyfalls.comunicacao.application.ConsultaDestinatarioPort;
import br.com.keyfalls.comunicacao.application.NotificacaoCandidatoEventHandler;
import br.com.keyfalls.comunicacao.domain.EnviadorEmailPort;
import br.com.keyfalls.concurso.domain.event.QuestaoAnulada;
import br.com.keyfalls.inscricao.domain.Inscricao;
import br.com.keyfalls.inscricao.domain.PedidoIsencao;
import br.com.keyfalls.inscricao.domain.SituacaoIsencao;
import br.com.keyfalls.inscricao.domain.StatusInscricao;
import br.com.keyfalls.inscricao.domain.event.IsencaoJulgada;
import br.com.keyfalls.logistica.domain.Fiscal;
import br.com.keyfalls.logistica.domain.Sala;
import br.com.keyfalls.recurso.application.HomologacaoConcursoPort;
import br.com.keyfalls.recurso.application.RecursoApplicationService;
import br.com.keyfalls.recurso.domain.Recurso;
import br.com.keyfalls.recurso.domain.RecursoRepository;
import br.com.keyfalls.shared.application.event.EventoProcessadoRepository;
import br.com.keyfalls.shared.domain.Alternativa;
import br.com.keyfalls.shared.domain.CPF;
import br.com.keyfalls.shared.domain.CandidatoId;
import br.com.keyfalls.shared.domain.CargoId;
import br.com.keyfalls.shared.domain.ConcursoId;
import br.com.keyfalls.shared.domain.Email;
import br.com.keyfalls.shared.domain.FichaDeRespostaId;
import br.com.keyfalls.shared.domain.InscricaoId;
import br.com.keyfalls.shared.domain.NumeroInscricao;
import br.com.keyfalls.shared.domain.Peso;
import br.com.keyfalls.shared.domain.PoliticaAnulacaoQuestao;
import br.com.keyfalls.shared.domain.ProvaId;
import br.com.keyfalls.shared.domain.QuestaoId;
import br.com.keyfalls.shared.domain.RecursoId;
import br.com.keyfalls.shared.domain.RegraDeNegocioException;
import br.com.keyfalls.shared.domain.SalaId;
import br.com.keyfalls.shared.domain.event.DomainEventPublisher;
import br.com.keyfalls.shared.domain.exception.CapacidadeSalaExcedidaException;
import br.com.keyfalls.shared.domain.exception.RecursosPendentesException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Suite de Testes de Coreografia de Eventos, Regras de Concorrencia de Dominio e Parser Optico
 * (100% JUnit 5 + Mockito, sem inicializar o container Spring Boot).
 */
class FluxoEventosEConcorrenciaIntegrationTest {

    private final CsvFichaParser csvFichaParser = new CsvFichaParser();

    @Test
    @DisplayName("Disparo duplicado de QuestaoAnulada (mesmo eventId ou novo eventId para mesma questao) NAO recalcula duas vezes e publica ResultadoRepublicado apos salvar lote")
    void deveGarantirIdempotenciaDuplaEOrdemEstritaNoRecalculoPorQuestaoAnulada() {
        FichaDeRespostaRepository fichaRepoPort = mock(FichaDeRespostaRepository.class);
        ResultadoRepository resultadoRepoPort = mock(ResultadoRepository.class);
        ConsultaMatrizApuracaoPort matrizPort = mock(ConsultaMatrizApuracaoPort.class);
        EventoProcessadoRepository eventoProcessadoPort = mock(EventoProcessadoRepository.class);
        ControleAnulacaoProcessadaPort controleAnulacaoPort = mock(ControleAnulacaoProcessadaPort.class);
        DomainEventPublisher eventPublisherPort = mock(DomainEventPublisher.class);

        Set<String> eventosProcessados = new HashSet<>();
        Set<String> anulacoesAplicadas = new HashSet<>();

        when(eventoProcessadoPort.jaFoiProcessado(any(), any()))
            .thenAnswer(inv -> eventosProcessados.contains(inv.getArgument(0) + ":" + inv.getArgument(1)));
        doAnswer(inv -> {
            eventosProcessados.add(inv.getArgument(0) + ":" + inv.getArgument(1));
            return null;
        }).when(eventoProcessadoPort).registrarProcessamento(any(), any(), any());

        when(controleAnulacaoPort.anulacaoJaAplicada(any(), any()))
            .thenAnswer(inv -> anulacoesAplicadas.contains(inv.getArgument(0) + ":" + inv.getArgument(1)));
        doAnswer(inv -> {
            anulacoesAplicadas.add(inv.getArgument(0) + ":" + inv.getArgument(1));
            return null;
        }).when(controleAnulacaoPort).registrarAnulacaoAplicada(any(), any(), any(), any());

        ConcursoId concursoId = ConcursoId.novo();
        CargoId cargoId = CargoId.novo();
        ProvaId provaId = ProvaId.novo();
        QuestaoId q1Anulada = QuestaoId.novo();
        QuestaoId q2Valida = QuestaoId.novo();

        Map<QuestaoId, Alternativa> gabarito = new LinkedHashMap<>();
        gabarito.put(q1Anulada, Alternativa.A);
        gabarito.put(q2Valida, Alternativa.B);

        FichaDeResposta fichaReal = FichaDeResposta.capturar(
            FichaDeRespostaId.novo(),
            InscricaoId.novo(),
            concursoId,
            Instant.parse("2026-10-20T18:00:00Z"),
            Map.of(provaId, Map.of(q1Anulada, Alternativa.E, q2Valida, Alternativa.B))
        );

        when(fichaRepoPort.listarPorConcurso(concursoId)).thenReturn(List.of(fichaReal));
        when(matrizPort.obterContextoAtualizadoPorProva(concursoId, provaId)).thenReturn(
            new ConsultaMatrizApuracaoPort.ContextoRecalculoCargo(
                cargoId,
                new PoliticaAnulacaoQuestao.PontoUniversalStrategy(),
                List.of(new CalculadoraDeNota.MatrizGabaritoProva(provaId, Peso.de(1), gabarito, Set.of(q1Anulada)))
            )
        );

        var handler = new RecalculoPorQuestaoAnuladaHandler(
            fichaRepoPort,
            resultadoRepoPort,
            matrizPort,
            eventoProcessadoPort,
            controleAnulacaoPort,
            new CalculadoraDeNota(),
            new ClassificadorDeCandidatos(),
            eventPublisherPort,
            Clock.fixed(Instant.parse("2026-11-04T15:00:00Z"), ZoneOffset.UTC)
        );

        QuestaoAnulada eventoOriginal = QuestaoAnulada.novo(
            concursoId, provaId, q1Anulada, "Erro material no enunciado", Instant.parse("2026-11-04T14:59:00Z")
        );
        QuestaoAnulada eventoDuplicadoOutroId = QuestaoAnulada.novo(
            concursoId, provaId, q1Anulada, "Reprocessamento acidental de fila", Instant.parse("2026-11-04T15:01:00Z")
        );

        handler.tratarQuestaoAnulada(eventoOriginal);
        handler.tratarQuestaoAnulada(eventoOriginal);
        handler.tratarQuestaoAnulada(eventoDuplicadoOutroId);

        InOrder ordemEstrita = inOrder(resultadoRepoPort, eventPublisherPort);
        ordemEstrita.verify(resultadoRepoPort, times(1)).salvarTodos(anyList());
        ordemEstrita.verify(eventPublisherPort, times(1)).publish(any(ResultadoRepublicado.class));

        verify(resultadoRepoPort, times(1)).salvarTodos(org.mockito.ArgumentMatchers.<List<Resultado>>argThat(
            lista -> lista.size() == 1 && lista.get(0).notaTotalPonderada().compareTo(new BigDecimal("100.00")) == 0
        ));
    }

    @Test
    @DisplayName("Falha ao enviar notificacao ao processar IsencaoJulgada NAO altera o estado da Inscricao ja homologada")
    void falhaNoNotificadorNaoDeveReverterJulgamentoDeIsencao() {
        UUID inscricaoId = UUID.randomUUID();
        UUID candidatoId = UUID.randomUUID();
        UUID concursoId = UUID.randomUUID();

        PedidoIsencao isencao = PedidoIsencao.reconstituir(
            "CadUnico NIS Validado",
            Instant.parse("2026-11-02T10:00:00Z"),
            SituacaoIsencao.DEFERIDA,
            "Comprovante autentico verificado pela comissao",
            Instant.parse("2026-11-04T12:00:00Z")
        );
        Inscricao inscricaoHomologada = Inscricao.reconstituir(
            new InscricaoId(inscricaoId),
            new NumeroInscricao("2026990001"),
            new CandidatoId(candidatoId),
            new ConcursoId(concursoId),
            CargoId.novo(),
            StatusInscricao.HOMOLOGADA,
            null,
            isencao
        );

        EnviadorEmailPort notificadorIndisponivelPort = mock(EnviadorEmailPort.class);
        doThrow(new RuntimeException("Falha simulada no envio de notificacao"))
            .when(notificadorIndisponivelPort).enviar(any());

        ConsultaDestinatarioPort destinatarioPort = mock(ConsultaDestinatarioPort.class);
        when(destinatarioPort.buscarPorCandidatoId(new CandidatoId(candidatoId)))
            .thenReturn(new ConsultaDestinatarioPort.DadosContatoCandidato("Ana Candidata", new Email("ana@candidata.com.br")));

        EventoProcessadoRepository eventoProcessadoPort = mock(EventoProcessadoRepository.class);
        when(eventoProcessadoPort.jaFoiProcessado(any(), any())).thenReturn(false);

        var handlerComunicacao = new NotificacaoCandidatoEventHandler(
            notificadorIndisponivelPort,
            destinatarioPort,
            eventoProcessadoPort,
            Clock.systemUTC()
        );

        IsencaoJulgada evento = IsencaoJulgada.novo(
            new InscricaoId(inscricaoId),
            new NumeroInscricao("2026990001"),
            new CandidatoId(candidatoId),
            new ConcursoId(concursoId),
            true,
            "Comprovante autentico verificado pela comissao",
            Instant.now()
        );

        assertThatThrownBy(() -> handlerComunicacao.tratarIsencaoJulgada(evento))
            .isInstanceOf(RuntimeException.class);

        assertThat(inscricaoHomologada.status()).isEqualTo(StatusInscricao.HOMOLOGADA);
        assertThat(inscricaoHomologada.pedidoIsencao().situacao()).isEqualTo(SituacaoIsencao.DEFERIDA);
    }

    @Test
    @DisplayName("Protecao de Capacidade em Sala: ocupar a ultima vaga impede nova ocupacao excedente")
    void deveImpedirOverbookingNaUltimaVagaDaSala() {
        Sala sala = new Sala(
            SalaId.novo(),
            "Sala Concorrente 01",
            1,
            CargoId.novo(),
            new Fiscal("Fiscal Sala 01", new CPF("52998224725"))
        );

        sala.ocuparUmaVaga();
        assertThat(sala.getVagasOcupadas()).isEqualTo(1);

        assertThatThrownBy(sala::ocuparUmaVaga)
            .isInstanceOf(CapacidadeSalaExcedidaException.class);
    }

    @Test
    @DisplayName("Protecao de Julgamento em Recurso: impede duplo julgamento do mesmo recurso")
    void deveImpedirDuploJulgamentoDoMesmoRecurso() {
        Recurso recurso = Recurso.interpor(
            RecursoId.novo(),
            ConcursoId.novo(),
            ProvaId.novo(),
            QuestaoId.novo(),
            CandidatoId.novo(),
            "Questao possui duas alternativas corretas conforme doutrina.",
            Instant.now()
        );

        recurso.registrarJulgamento("DEFERIDO", "Parecer Examinador A", Instant.now());
        assertThat(recurso.foiJulgado()).isTrue();

        assertThatThrownBy(() -> recurso.registrarJulgamento("INDEFERIDO", "Parecer Examinador B", Instant.now()))
            .isInstanceOf(RegraDeNegocioException.class)
            .hasMessageContaining("ja foi julgado anteriormente");
    }

    @Test
    @DisplayName("Trava do Resultado Final: deve bloquear homologacao enquanto existir ao menos 1 recurso pendente")
    void deveBloquearHomologacaoResultadoFinalEnquantoHouverRecursoPendente() {
        UUID concursoId = UUID.randomUUID();
        RecursoRepository recursoRepo = mock(RecursoRepository.class);
        HomologacaoConcursoPort homologacaoPort = mock(HomologacaoConcursoPort.class);
        DomainEventPublisher eventPublisher = mock(DomainEventPublisher.class);

        when(recursoRepo.contarPendentesPorConcurso(new ConcursoId(concursoId))).thenReturn(1L);

        RecursoApplicationService service = new RecursoApplicationService(recursoRepo, homologacaoPort, eventPublisher);

        assertThatThrownBy(() -> service.homologarResultadoFinal(concursoId))
            .isInstanceOf(RecursosPendentesException.class)
            .hasMessageContaining("recursos aguardando julgamento");
    }

    @Test
    @DisplayName("Importacao de Fichas: deve tratar DUPLA_MARCACAO (*), EM_BRANCO (' ') e rejeitar arquivo com colunas faltantes/excedentes ou simbolo invalido")
    void deveTratarMarcacaoDuplaEmBrancoERejeitarLayoutsCorrompidosNaImportacao() {
        UUID provaUuid = UUID.randomUUID();
        String csvValidoComDuplaEBranco =
            "2026000001;" + provaUuid + ";A;*; ;E\n";

        var lidas = csvFichaParser.lerStream(
            new ByteArrayInputStream(csvValidoComDuplaEBranco.getBytes(StandardCharsets.UTF_8)),
            List.of(1, 2, 3, 4)
        );

        assertThat(lidas).hasSize(1);
        var marcacoes = lidas.get(0).marcacoesPorOrdemQuestao();
        assertThat(marcacoes.get(1).status()).isEqualTo(FichaRespostaParserPort.StatusMarcacaoOptica.VALIDA);
        assertThat(marcacoes.get(2).status()).isEqualTo(FichaRespostaParserPort.StatusMarcacaoOptica.DUPLA_MARCACAO);
        assertThat(marcacoes.get(2).paraAlternativaApuravel()).isNull();
        assertThat(marcacoes.get(3).status()).isEqualTo(FichaRespostaParserPort.StatusMarcacaoOptica.EM_BRANCO);
        assertThat(marcacoes.get(3).paraAlternativaApuravel()).isNull();

        String csvMenosRespostas = "2026000001;" + provaUuid + ";A;B;C\n";
        assertThatThrownBy(() -> csvFichaParser.lerStream(
            new ByteArrayInputStream(csvMenosRespostas.getBytes(StandardCharsets.UTF_8)),
            List.of(1, 2, 3, 4)
        ))
            .isInstanceOf(RegraDeNegocioException.class)
            .hasMessageContaining("quantidade divergente de colunas");

        String csvSimboloInvalido = "2026000001;" + provaUuid + ";A;Z;C;D\n";
        assertThatThrownBy(() -> csvFichaParser.lerStream(
            new ByteArrayInputStream(csvSimboloInvalido.getBytes(StandardCharsets.UTF_8)),
            List.of(1, 2, 3, 4)
        ))
            .isInstanceOf(RegraDeNegocioException.class)
            .hasMessageContaining("Simbolo optico invalido");
    }
}
