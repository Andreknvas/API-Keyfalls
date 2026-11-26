package br.com.keyfalls.logistica.interfaces.rest;

import br.com.keyfalls.logistica.application.LogisticaUseCases;
import br.com.keyfalls.logistica.interfaces.rest.dto.LogisticaDtos.AlocacaoExecutadaResponse;
import br.com.keyfalls.logistica.interfaces.rest.dto.LogisticaDtos.CadastrarLocalProvaRequest;
import br.com.keyfalls.logistica.interfaces.rest.dto.LogisticaDtos.ListaPresencaResponse;
import br.com.keyfalls.logistica.interfaces.rest.dto.LogisticaDtos.LocalProvaResponse;
import br.com.keyfalls.logistica.interfaces.rest.dto.LogisticaDtos.RegistrarPresencasSalaRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.Objects;
import java.util.UUID;

@RestController //porta de entrada REST da API
@Tag(name = "3. Logistica de Prova", description = "Locais de prova, salas homogeneas por cargo, alocacao por proximidade e lista de presenca")
@SecurityRequirement(name = "bearerJwt") //autenticação via token JWT
public class LogisticaController {

    private final LogisticaUseCases logisticaUseCases; //conexao para a camada de regras

    public LogisticaController(LogisticaUseCases logisticaUseCases) {
        this.logisticaUseCases = Objects.requireNonNull(logisticaUseCases);
    }

    @PostMapping("/concursos/{id}/locais") //1- Cadastrar escola/local de prova
    @PreAuthorize("hasRole('ADMIN')") 
    @Operation(summary = "Credencia um local de prova com suas salas (vinculadas a cargos) e fiscais")
    public ResponseEntity<LocalProvaResponse> cadastrarLocal(
        @PathVariable("id") UUID concursoId,
        @Valid @RequestBody CadastrarLocalProvaRequest request //validação
    ) {
        var out = logisticaUseCases.cadastrarLocalSalasEFiscais(request.toCommand(concursoId)); //volta a lógica principal
        return ResponseEntity
            .created(URI.create("/concursos/" + concursoId + "/locais/" + out.localDeProvaId())) //retorna status 201 (CRIADO)
            .body(LocalProvaResponse.from(out));
    }

    @PostMapping("/concursos/{id}/alocacoes") //2- Distribuir candidatos nas salas
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Executa o AlocadorDeSalas distribuindo candidatos homologados por proximidade/bairro")
    @ApiResponses({
        @ApiResponse(responseCode = "202", description = "Alocacao em lote processada"),
        @ApiResponse(responseCode = "409", description = "Capacidade maxima das salas excedida para o cargo"),
        @ApiResponse(responseCode = "422", description = "Incompatibilidade de cargo na sala")
    })
    public ResponseEntity<AlocacaoExecutadaResponse> executarAlocacoes(@PathVariable("id") UUID concursoId) {
        var out = logisticaUseCases.executarAlocacaoPorProximidade(concursoId); //chamando o algoritmo de alocação
        return ResponseEntity.accepted().body(AlocacaoExecutadaResponse.from(out)); //retorna status 202 (Aceito)
    }

    @PostMapping("/salas/{id}/presencas") //3- Registrar chamada no dia da prova
    @PreAuthorize("hasAnyRole('FISCAL', 'ADMIN')") //fiscais tambem
    @Operation(summary = "Registra a lista de presenca assinada pelos candidatos na sala")
    public ResponseEntity<ListaPresencaResponse> registrarPresencas(
        @PathVariable("id") UUID salaId,
        @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt, //pega os dados do usuário logado pelo token
        @Valid @RequestBody RegistrarPresencasSalaRequest request
    ) {
        UUID operadorId = UUID.fromString(jwt.getSubject()); //pega o id de quem está registrando
        var out = logisticaUseCases.registrarListaDePresenca(request.toCommand(salaId, operadorId)); //salva a lista de presença
        return ResponseEntity.ok(ListaPresencaResponse.from(out)); //retorna status 200 (OK)
    }
}
