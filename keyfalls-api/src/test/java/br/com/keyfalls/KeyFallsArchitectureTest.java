package br.com.keyfalls;

import br.com.keyfalls.shared.domain.AggregateRoot;
import com.tngtech.archunit.core.domain.properties.CanBeAnnotated;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.Architectures;
import com.tngtech.archunit.library.dependencies.SlicesRuleDefinition;
import jakarta.persistence.Entity;
import org.springframework.web.bind.annotation.RestController;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Suite de Governanca Arquitetural (ArchUnit) da API KeyFalls — DDD Pragmatico com Spring Data JPA / Hibernate.
 * Garante:
 * 1) Entidades @Entity unificadas diretamente no pacote domain;
 * 2) Camadas domain e application livres de acoplamento com a camada web/interfaces;
 * 3) Proibicao de expor AggregateRoots ou @Entity diretamente nos RestControllers;
 * 4) Ausencia de ciclos entre Bounded Contexts.
 */
@AnalyzeClasses(
    packages = "br.com.keyfalls",
    importOptions = ImportOption.DoNotIncludeTests.class
)
class KeyFallsArchitectureTest {

    @ArchTest
    static final ArchRule dominioNaoPodeDependerDeCamadaWebOuControllers =
        noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat()
            .resideInAnyPackage(
                "org.springframework.web..",
                "..interfaces..",
                "..application.."
            )
            .allowEmptyShould(true)
            .because("No DDD Pragmatico, o dominio contem as entidades @Entity e repositorios JPA, mas jamais conhece HTTP ou camadas superiores.");

    @ArchTest
    static final ArchRule aplicacaoNaoPodeDependerDeCamadaWeb =
        noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat()
            .resideInAnyPackage(
                "org.springframework.web..",
                "..interfaces.."
            )
            .allowEmptyShould(true)
            .because("Servicos de aplicacao (@Service) orquestram o dominio e transacoes, sem acoplamento com controllers HTTP.");

    @ArchTest
    static final ArchRule direcaoDeCamadasPragmaticDddDeveSerRespeitada =
        Architectures.layeredArchitecture()
            .consideringOnlyDependenciesInAnyPackage("br.com.keyfalls..")
            .layer("Domain").definedBy("..domain..")
            .layer("Application").definedBy("..application..")
            .layer("Infrastructure").definedBy("..infrastructure..")
            .layer("Interfaces").definedBy("..interfaces..")
            .whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Infrastructure", "Interfaces")
            .whereLayer("Application").mayOnlyBeAccessedByLayers("Infrastructure", "Interfaces")
            .whereLayer("Interfaces").mayNotBeAccessedByAnyLayer()
            .allowEmptyShould(true)
            .because("A camada de Interfaces (Web/Controllers) fica no topo e nao pode ser acessada pelas camadas internas.");

    @ArchTest
    static final ArchRule entidadesJpaDevemResidirExclusivamenteEmDomain =
        classes()
            .that().areAnnotatedWith(Entity.class)
            .should().resideInAPackage("..domain..")
            .allowEmptyShould(true)
            .because("No DDD Pragmatico, as proprias entidades e agregados de dominio sao mapeados com @Entity sem duplicacao.");

    @ArchTest
    static final ArchRule controllersRestNaoPodemExporEntidadesJpaNemAggregateRootsDiretamente =
        methods()
            .that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
            .and().arePublic()
            .should().notHaveRawReturnType(assignableTo(AggregateRoot.class))
            .andShould().notHaveRawReturnType(CanBeAnnotated.Predicates.annotatedWith(Entity.class))
            .allowEmptyShould(true)
            .because("Endpoints REST devem retornar exclusivamente DTOs de Response ou ResponseEntity<DTO>.");

    @ArchTest
    static final ArchRule ausenciaTotalDeCiclosEntreBoundedContexts =
        SlicesRuleDefinition.slices()
            .matching("br.com.keyfalls.(*)..")
            .should().beFreeOfCycles()
            .allowEmptyShould(true)
            .because("Dependencias ciclicas entre contextos inviabilizam a modularidade.");
}
