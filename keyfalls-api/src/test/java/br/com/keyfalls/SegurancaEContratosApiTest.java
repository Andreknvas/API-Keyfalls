package br.com.keyfalls;

import br.com.keyfalls.apuracao.application.ApuracaoUseCases;
import br.com.keyfalls.apuracao.interfaces.rest.ApuracaoController;
import br.com.keyfalls.inscricao.application.InscricaoConsultasEIsencaoUseCases;
import br.com.keyfalls.inscricao.application.RealizarInscricaoUseCase;
import br.com.keyfalls.inscricao.interfaces.rest.InscricaoController;
import br.com.keyfalls.recurso.application.RecursoUseCases;
import br.com.keyfalls.recurso.interfaces.rest.RecursoController;
import br.com.keyfalls.shared.domain.exception.PropriedadeRecursoVioladaException;
import br.com.keyfalls.shared.domain.exception.RecursosPendentesException;
import br.com.keyfalls.shared.interfaces.rest.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;

import java.net.URI;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Suite Unitaria Rapida de Seguranca (Anti-IDOR) e Contratos REST (RFC 7807 ProblemDetail)
 * sem inicializar o container Spring Boot.
 */
class SegurancaEContratosApiTest {

    private final GlobalExceptionHandler exceptionHandler = new GlobalExceptionHandler();

    @Test
    @DisplayName("Anti-IDOR: Candidato A autenticado tentando ler boleto do Candidato B recebe 403 Forbidden (ProblemDetail)")
    void deveBloquearIdorQuandoCandidatoATentarAcessarBoletoDoCandidatoB() {
        RealizarInscricaoUseCase realizarUseCase = mock(RealizarInscricaoUseCase.class);
        InscricaoConsultasEIsencaoUseCases consultasUseCase = mock(InscricaoConsultasEIsencaoUseCases.class);
        InscricaoController controller = new InscricaoController(realizarUseCase, consultasUseCase);

        UUID candidatoAId = UUID.randomUUID();
        UUID inscricaoDoCandidatoB = UUID.randomUUID();
        Jwt jwt = tokenComPerfil(candidatoAId, "ROLE_CANDIDATO");

        when(consultasUseCase.consultarBoleto(inscricaoDoCandidatoB, candidatoAId, false))
            .thenThrow(new PropriedadeRecursoVioladaException(
                "Acesso negado: a inscricao solicitada pertence a outro candidato."
            ));

        assertThatThrownBy(() -> controller.consultarBoleto(inscricaoDoCandidatoB, jwt))
            .isInstanceOf(PropriedadeRecursoVioladaException.class);

        HttpServletRequest req = mockRequest("/inscricoes/" + inscricaoDoCandidatoB + "/boleto");
        ProblemDetail problem = exceptionHandler.handleForbidden(
            new PropriedadeRecursoVioladaException("Acesso negado: a inscricao solicitada pertence a outro candidato."),
            req
        );

        assertThat(problem.getStatus()).isEqualTo(403);
        assertThat(problem.getTitle()).isEqualTo("Acesso Negado ao Recurso");
        assertThat(problem.getType()).isEqualTo(URI.create("https://api.keyfalls.com.br/erros/acesso-negado"));
    }

    @Test
    @DisplayName("Anti-IDOR: Candidato A autenticado tentando consultar pedido de isencao do Candidato B recebe 403 Forbidden")
    void deveBloquearIdorQuandoCandidatoATentarConsultarIsencaoDoCandidatoB() {
        RealizarInscricaoUseCase realizarUseCase = mock(RealizarInscricaoUseCase.class);
        InscricaoConsultasEIsencaoUseCases consultasUseCase = mock(InscricaoConsultasEIsencaoUseCases.class);
        InscricaoController controller = new InscricaoController(realizarUseCase, consultasUseCase);

        UUID candidatoAId = UUID.randomUUID();
        UUID isencaoDoCandidatoB = UUID.randomUUID();
        Jwt jwt = tokenComPerfil(candidatoAId, "ROLE_CANDIDATO");

        when(consultasUseCase.consultarIsencao(isencaoDoCandidatoB, candidatoAId, false))
            .thenThrow(new PropriedadeRecursoVioladaException(
                "Acesso negado: o pedido de isencao pertence a outro candidato."
            ));

        assertThatThrownBy(() -> controller.consultarIsencao(isencaoDoCandidatoB, jwt))
            .isInstanceOf(PropriedadeRecursoVioladaException.class);
    }

    @Test
    @DisplayName("Upload Seguro (400): deve rejeitar extensao executavel (.exe) ou arquivo vazio em POST /fichas/importacao")
    void deveRejeitarUploadDeExtensaoProibidaNoImportadorDeFichas() {
        ApuracaoUseCases apuracaoUseCases = mock(ApuracaoUseCases.class);
        ApuracaoController controller = new ApuracaoController(apuracaoUseCases);

        MockMultipartFile arquivoMalicioso = new MockMultipartFile(
            "arquivo", "exploit.exe", "application/octet-stream", "MZ-payload".getBytes()
        );

        assertThatThrownBy(() -> controller.importarFichas(UUID.randomUUID(), arquivoMalicioso))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Formato invalido. Envie apenas arquivos .csv ou .txt.");

        verifyNoInteractions(apuracaoUseCases);
    }

    @Test
    @DisplayName("Trava 409 Conflict ProblemDetail: POST /concursos/{id}/resultado-final bloqueia homologacao se houver recursos pendentes")
    void deveRetornar409ConflictAoPublicarResultadoFinalComRecursoPendente() {
        RecursoUseCases recursoUseCases = mock(RecursoUseCases.class);
        RecursoController controller = new RecursoController(recursoUseCases);

        UUID concursoId = UUID.randomUUID();
        when(recursoUseCases.homologarResultadoFinal(concursoId))
            .thenThrow(new RecursosPendentesException(
                "Existem 3 recursos com status PENDENTE aguardando parecer da banca."
            ));

        assertThatThrownBy(() -> controller.homologarResultadoFinal(concursoId))
            .isInstanceOf(RecursosPendentesException.class);

        HttpServletRequest req = mockRequest("/concursos/" + concursoId + "/resultado-final");
        ProblemDetail problem = exceptionHandler.handleConflict(
            new RecursosPendentesException("Existem 3 recursos com status PENDENTE aguardando parecer da banca."),
            req
        );

        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getType()).isEqualTo(URI.create("https://api.keyfalls.com.br/erros/conflito-negocio"));
    }

    private static Jwt tokenComPerfil(UUID subjectId, String role) {
        return Jwt.withTokenValue("token-teste")
            .header("alg", "HS256")
            .subject(subjectId.toString())
            .claim("roles", List.of(role))
            .build();
    }

    private static HttpServletRequest mockRequest(String uri) {
        HttpServletRequest req = mock(HttpServletRequest.class);
        when(req.getRequestURI()).thenReturn(uri);
        return req;
    }
}
