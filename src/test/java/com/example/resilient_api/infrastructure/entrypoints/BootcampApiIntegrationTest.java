package com.example.resilient_api.infrastructure.entrypoints;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.exceptions.TechnicalException;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDeletionResult;
import com.example.resilient_api.domain.model.CapacityDeletion;
import com.example.resilient_api.domain.model.BootcampDetailsPage;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.usecase.BootcampUseCase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.reactive.AutoConfigureWebTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.sql.init.mode=never",
                "report-service.delivery.enabled=false",
                "capacity-service.base-url=http://localhost:8082",
                "spring.r2dbc.username=test",
                "spring.r2dbc.password=test"
        })
@AutoConfigureWebTestClient(timeout = "PT30S")
class BootcampApiIntegrationTest {
    @Autowired
    private WebTestClient webTestClient;

    @MockBean
    private BootcampUseCase bootcampUseCase;

    @BeforeEach
    void resetMocks() {
        reset(bootcampUseCase);
    }

    @Test
    void returnsCreatedBootcamp() {
        when(bootcampUseCase.register(any())).thenReturn(Mono.just(bootcamp()));

        webTestClient.post()
                .uri("/bootcamps")
                .header("X-Role", "ADMIN")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        {
                          "nombre": "Bootcamp Java",
                          "descripcion": "Formación intensiva",
                          "fechaLanzamiento": "2027-01-15",
                          "duracionDias": 30,
                          "horaInicio": "08:00",
                          "horaFin": "12:00",
                          "capacidadIds": [1]
                        }
                        """)
                .exchange()
                .expectStatus().isCreated()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.id").isEqualTo(42)
                .jsonPath("$.capacidadIds[0]").isEqualTo(1);
    }

    @Test
    void centralHandlerReturnsBadRequestForBusinessValidationErrors() {
        when(bootcampUseCase.register(any()))
                .thenReturn(Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_CAPACITY_COUNT)));

        webTestClient.post()
                .uri("/bootcamps")
                .header("X-Role", "ADMIN")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        {
                          "nombre": "Bootcamp Java",
                          "descripcion": "Formación intensiva",
                          "fechaLanzamiento": "2027-01-15",
                          "duracionDias": 30,
                          "horaInicio": "08:00",
                          "horaFin": "12:00",
                          "capacidadIds": [1]
                        }
                        """)
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].param").isEqualTo("capacidadIds");
    }

    @Test
    void centralHandlerReturnsConflictForConcurrentUniqueNameViolation() {
        when(bootcampUseCase.register(any()))
                .thenReturn(Mono.error(new DataIntegrityViolationException("duplicate key")));

        webTestClient.post()
                .uri("/bootcamps")
                .header("X-Role", "ADMIN")
                .header("Content-Type", "application/json")
                .bodyValue("""
                        {
                          "nombre": "Bootcamp Java",
                          "descripcion": "Formación intensiva",
                          "fechaLanzamiento": "2027-01-15",
                          "duracionDias": 30,
                          "horaInicio": "08:00",
                          "horaFin": "12:00",
                          "capacidadIds": [1]
                        }
                        """)
                .exchange()
                .expectStatus().isEqualTo(409)
                .expectBody()
                .jsonPath("$.errors[0].param").isEqualTo("nombre");
    }

    @Test
    void malformedJsonIsHandledAsBadRequest() {
        webTestClient.post()
                .uri("/bootcamps")
                .header("X-Role", "ADMIN")
                .header("Content-Type", "application/json")
                .bodyValue("{")
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.code").isNotEmpty();
    }

    @Test
    void routeFilterRequiresOneAdminRoleHeader() {
        String body = """
                {
                  "nombre": "Bootcamp Java",
                  "descripcion": "Formación intensiva",
                  "fechaLanzamiento": "2027-01-15",
                  "duracionDias": 30,
                  "horaInicio": "08:00",
                  "horaFin": "12:00",
                  "capacidadIds": [1]
                }
                """;

        for (String[] roles : List.of(
                new String[]{},
                new String[]{"USER"},
                new String[]{"ADMIN", "USER"})) {
            webTestClient.post()
                    .uri("/bootcamps")
                    .headers(headers -> {
                        for (String role : roles) {
                            headers.add("X-Role", role);
                        }
                    })
                    .header("Content-Type", "application/json")
                    .bodyValue(body)
                    .exchange()
                    .expectStatus().isForbidden()
                    .expectBody()
                    .jsonPath("$.errors[0].code").isEqualTo("403-BOOTCAMP-01")
                    .jsonPath("$.errors[0].param").isEqualTo("X-Role");
        }
        verify(bootcampUseCase, never()).register(any());

        when(bootcampUseCase.register(any())).thenReturn(Mono.just(bootcamp()));
        webTestClient.post()
                .uri("/bootcamps")
                .header("X-Role", "ADMIN")
                .header("Content-Type", "application/json")
                .bodyValue(body)
                .exchange()
                .expectStatus().isCreated();
    }

    @Test
    void publishesOpenApiAndSwaggerUi() {
        webTestClient.get()
                .uri("/v3/api-docs")
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.info.title").isEqualTo("ms-bootcamp API")
                .jsonPath("$.paths['/bootcamps'].post").exists()
                .jsonPath("$.paths['/bootcamps'].get.operationId").isEqualTo("listBootcamps")
                .jsonPath("$.paths['/bootcamps'].get.responses['503']").exists()
                .jsonPath("$.paths['/bootcamps'].post.operationId").isEqualTo("registerBootcamp")
                .jsonPath("$.paths['/bootcamps'].post.tags[0]").isEqualTo("Bootcamps")
                .jsonPath("$.paths['/bootcamps'].post.parameters[0].name").isEqualTo("X-Role")
                .jsonPath("$.paths['/bootcamps'].post.parameters[0].required").isEqualTo(true)
                .jsonPath("$.paths['/bootcamps'].post.parameters[0].schema.enum[0]").isEqualTo("ADMIN")
                .jsonPath("$.paths['/bootcamps'].post.requestBody.content['application/json'].examples['Bootcamp Java']").exists()
                .jsonPath("$.paths['/bootcamps'].post.requestBody.content['application/json'].schema['$ref']")
                .isEqualTo("#/components/schemas/BootcampRequest")
                .jsonPath("$.paths['/bootcamps'].post.responses['201']").exists()
                .jsonPath("$.paths['/bootcamps'].post.responses['201'].content['application/json'].examples['Bootcamp registrado']").exists()
                .jsonPath("$.paths['/bootcamps'].post.responses['201'].content['application/json'].schema['$ref']")
                .isEqualTo("#/components/schemas/BootcampResponse")
                .jsonPath("$.paths['/bootcamps'].post.responses['400'].content['application/json'].schema['$ref']")
                .isEqualTo("#/components/schemas/ErrorResponse")
                .jsonPath("$.paths['/bootcamps'].post.responses['403'].content['application/json'].schema['$ref']")
                .isEqualTo("#/components/schemas/ErrorResponse")
                .jsonPath("$.paths['/bootcamps'].post.responses['409']").exists()
                .jsonPath("$.paths['/bootcamps'].post.responses['409'].content['application/json'].schema['$ref']")
                .isEqualTo("#/components/schemas/ErrorResponse")
                .jsonPath("$.paths['/bootcamps'].post.responses['415']").exists()
                .jsonPath("$.paths['/bootcamps'].post.responses['500']").exists()
                .jsonPath("$.components.schemas.BootcampRequest.properties.nombre.maxLength").isEqualTo(50)
                .jsonPath("$.components.schemas.BootcampRequest.properties.descripcion.maxLength").isEqualTo(100)
                .jsonPath("$.components.schemas.BootcampRequest.properties.fechaLanzamiento.format").isEqualTo("date")
                .jsonPath("$.components.schemas.BootcampRequest.properties.duracionDias.minimum").isEqualTo(1)
                .jsonPath("$.components.schemas.BootcampRequest.properties.capacidadIds.minItems").isEqualTo(1)
                .jsonPath("$.components.schemas.BootcampRequest.properties.capacidadIds.maxItems").isEqualTo(4)
                .jsonPath("$.components.schemas.BootcampRequest.properties.capacidadIds.uniqueItems").isEqualTo(true)
                .jsonPath("$.components.schemas.BootcampResponse.properties.id.readOnly").isEqualTo(true)
                .jsonPath("$.components.schemas.ErrorResponse.properties.errors").exists()
                .jsonPath("$.components.schemas.ErrorDetail.properties.param.example").isEqualTo("capacidadIds");

        String location = webTestClient.get()
                .uri("/swagger-ui.html")
                .exchange()
                .expectStatus().is3xxRedirection()
                .returnResult(Void.class)
                .getResponseHeaders()
                .getFirst("Location");
        assertThat(location).isNotBlank();
        webTestClient.get()
                .uri(location)
                .exchange()
                .expectStatus().isOk()
                .expectBody(String.class)
                .value(body -> assertThat(body).contains("Swagger UI"));
    }

    @Test
    void listsBootcampsWithNestedCapacitiesAndMetadata() {
        var details = new BootcampDetailsPage(List.of(new BootcampDetailsPage.Item(bootcamp(),
                List.of(new Capacity(1L, "Backend", List.of(new Capacity.Technology(2L, "Java")))))), 11);
        when(bootcampUseCase.list(any())).thenReturn(Mono.just(details));
        webTestClient.get().uri("/bootcamps?page=1&size=10&sortBy=cantidadCapacidades&direction=desc")
                .header("X-Role", "ADMIN").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.content[0].id").isEqualTo(42)
                .jsonPath("$.content[0].capacidades[0].id").isEqualTo(1)
                .jsonPath("$.content[0].capacidades[0].nombre").isEqualTo("Backend")
                .jsonPath("$.content[0].capacidades[0].tecnologias[0].nombre").isEqualTo("Java")
                .jsonPath("$.totalElements").isEqualTo(11)
                .jsonPath("$.totalPages").isEqualTo(2)
                .jsonPath("$.page").isEqualTo(1)
                .jsonPath("$.sortBy").isEqualTo("cantidadCapacidades")
                .jsonPath("$.direction").isEqualTo("DESC");
        verify(bootcampUseCase).list(new BootcampListQuery(1, 10,
                BootcampListQuery.SortBy.CANTIDAD_CAPACIDADES, BootcampListQuery.Direction.DESC));
    }

    @Test
    void validatesPaginationAndRequiresAdmin() {
        for (String query : List.of("page=-1", "page=abc", "size=0", "size=101", "direction=sideways",
                "sortBy=other", "page=1&page=2")) {
            webTestClient.get().uri("/bootcamps?" + query).header("X-Role", "ADMIN")
                    .exchange().expectStatus().isBadRequest();
        }
        webTestClient.get().uri("/bootcamps").exchange().expectStatus().isForbidden()
                .expectBody().jsonPath("$.errors[0].code").isEqualTo("403-BOOTCAMP-02");
        verify(bootcampUseCase, never()).list(any());
    }

    @Test
    void defaultsAndEmptyPageAreReturned() {
        when(bootcampUseCase.list(any())).thenReturn(Mono.just(new BootcampDetailsPage(List.of(), 0)));
        webTestClient.get().uri("/bootcamps").header("X-Role", "ADMIN").exchange().expectStatus().isOk()
                .expectBody().jsonPath("$.content").isEmpty()
                .jsonPath("$.page").isEqualTo(0).jsonPath("$.size").isEqualTo(10)
                .jsonPath("$.totalPages").isEqualTo(0).jsonPath("$.direction").isEqualTo("ASC");
        verify(bootcampUseCase).list(new BootcampListQuery(0, 10,
                BootcampListQuery.SortBy.NOMBRE, BootcampListQuery.Direction.ASC));
    }

    @Test
    void capacityFailureIsHandledInSpringContextWithoutLeakingDetails() {
        when(bootcampUseCase.list(any())).thenReturn(Mono.error(new TechnicalException(
                new IllegalStateException("private downstream details"), TechnicalMessage.CAPACITY_SERVICE_UNAVAILABLE)));
        webTestClient.get().uri("/bootcamps").header("X-Role", "ADMIN").exchange()
                .expectStatus().isEqualTo(503).expectBody(String.class)
                .value(body -> assertThat(body).contains("503-BOOTCAMP-01").doesNotContain("private downstream details"));
    }

    @Test
    void deleteReturnsOkWhenFinishedAndAcceptedWhenPending() {
        var deleted = List.of(new CapacityDeletion(5L, CapacityDeletion.Status.ELIMINADA));
        when(bootcampUseCase.delete(1L)).thenReturn(Mono.just(new BootcampDeletionResult(1L, false, deleted)));
        when(bootcampUseCase.delete(2L)).thenReturn(Mono.just(new BootcampDeletionResult(2L, true,
                List.of(new CapacityDeletion(5L, CapacityDeletion.Status.PENDIENTE)))));

        webTestClient.delete().uri("/bootcamps/1").header("X-Role", "ADMIN").exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.bootcampId").isEqualTo(1)
                .jsonPath("$.pending").isEqualTo(false)
                .jsonPath("$.capacidades[0].id").isEqualTo(5)
                .jsonPath("$.capacidades[0].status").isEqualTo("ELIMINADA");
        webTestClient.delete().uri("/bootcamps/2").header("X-Role", "ADMIN").exchange()
                .expectStatus().isAccepted()
                .expectBody()
                .jsonPath("$.pending").isEqualTo(true)
                .jsonPath("$.capacidades[0].status").isEqualTo("PENDIENTE");
    }

    @Test
    void deleteRejectsInvalidIdsAndMissingAdminRole() {
        for (String id : List.of("abc", "0", "-1")) {
            webTestClient.delete().uri("/bootcamps/" + id).header("X-Role", "ADMIN").exchange()
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.errors[0].code").isEqualTo("400-BOOTCAMP-08")
                    .jsonPath("$.errors[0].param").isEqualTo("id");
        }
        webTestClient.delete().uri("/bootcamps/1").header("X-Role", "USER").exchange()
                .expectStatus().isForbidden()
                .expectBody().jsonPath("$.errors[0].code").isEqualTo("403-BOOTCAMP-03");
        verify(bootcampUseCase, never()).delete(any());
    }

    @Test
    void deleteMapsMissingBootcampAndReviewToCentralErrors() {
        when(bootcampUseCase.delete(1L))
                .thenReturn(Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_NOT_FOUND)));
        when(bootcampUseCase.delete(2L))
                .thenReturn(Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_DELETION_IN_REVIEW)));

        webTestClient.delete().uri("/bootcamps/1").header("X-Role", "ADMIN").exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.errors[0].code").isEqualTo("404-BOOTCAMP-01");
        webTestClient.delete().uri("/bootcamps/2").header("X-Role", "ADMIN").exchange()
                .expectStatus().isEqualTo(409)
                .expectBody().jsonPath("$.errors[0].code").isEqualTo("409-BOOTCAMP-02");
    }

    @Test
    void documentsDeleteOperation() {
        webTestClient.get().uri("/v3/api-docs").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.paths['/bootcamps/{id}'].delete.operationId").isEqualTo("deleteBootcamp")
                .jsonPath("$.paths['/bootcamps/{id}'].delete.responses['200']").exists()
                .jsonPath("$.paths['/bootcamps/{id}'].delete.responses['202']").exists()
                .jsonPath("$.paths['/bootcamps/{id}'].delete.responses['404']").exists()
                .jsonPath("$.paths['/bootcamps/{id}'].delete.responses['409']").exists()
                .jsonPath("$.components.schemas.BootcampDeletionResponse").exists();
    }

    @Test
    void registrationResponseIncludesScheduleAndDerivedEndDate() {
        when(bootcampUseCase.register(any())).thenReturn(Mono.just(bootcamp()));

        webTestClient.post()
                .uri("/bootcamps")
                .header("X-Role", "ADMIN")
                .header("Content-Type", "application/json")
                .bodyValue(validBody("\"horaInicio\": \"08:00\", \"horaFin\": \"12:00\""))
                .exchange()
                .expectStatus().isCreated()
                .expectBody()
                .jsonPath("$.horaInicio").isEqualTo("08:00")
                .jsonPath("$.horaFin").isEqualTo("12:00")
                .jsonPath("$.fechaFin").isEqualTo("2027-02-13");
    }

    @Test
    void rejectsScheduleTimesWithInvalidFormat() {
        for (String schedule : List.of(
                "\"horaInicio\": \"8:00\", \"horaFin\": \"12:00\"",
                "\"horaInicio\": \"08:00:00\", \"horaFin\": \"12:00\"",
                "\"horaInicio\": \"25:00\", \"horaFin\": \"12:00\"",
                "\"horaInicio\": \"08:00\", \"horaFin\": \"mediodia\"")) {
            webTestClient.post()
                    .uri("/bootcamps")
                    .header("X-Role", "ADMIN")
                    .header("Content-Type", "application/json")
                    .bodyValue(validBody(schedule))
                    .exchange()
                    .expectStatus().isBadRequest();
        }
        verify(bootcampUseCase, never()).register(any());
    }

    @Test
    void returnsBadRequestWhenScheduleIsInvalid() {
        when(bootcampUseCase.register(any()))
                .thenReturn(Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_SCHEDULE)));

        webTestClient.post()
                .uri("/bootcamps")
                .header("X-Role", "ADMIN")
                .header("Content-Type", "application/json")
                .bodyValue(validBody("\"horaInicio\": \"12:00\", \"horaFin\": \"08:00\""))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.errors[0].code").isEqualTo("400-BOOTCAMP-09")
                .jsonPath("$.errors[0].param").isEqualTo("horaInicio");
    }

    @Test
    void getsBootcampByIdWithoutRoleHeader() {
        when(bootcampUseCase.findById(42L)).thenReturn(Mono.just(bootcamp()));

        webTestClient.get()
                .uri("/bootcamps/42")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().contentTypeCompatibleWith(MediaType.APPLICATION_JSON)
                .expectBody()
                .jsonPath("$.id").isEqualTo(42)
                .jsonPath("$.nombre").isEqualTo("Bootcamp Java")
                .jsonPath("$.fechaLanzamiento").isEqualTo("2027-01-15")
                .jsonPath("$.duracionDias").isEqualTo(30)
                .jsonPath("$.fechaFin").isEqualTo("2027-02-13")
                .jsonPath("$.horaInicio").isEqualTo("08:00")
                .jsonPath("$.horaFin").isEqualTo("12:00")
                .jsonPath("$.capacidadIds").doesNotExist();
    }

    @Test
    void getByIdReturnsNotFoundWhenBootcampDoesNotExist() {
        when(bootcampUseCase.findById(99L))
                .thenReturn(Mono.error(new BusinessException(TechnicalMessage.BOOTCAMP_NOT_FOUND)));

        webTestClient.get().uri("/bootcamps/99").exchange()
                .expectStatus().isNotFound()
                .expectBody().jsonPath("$.errors[0].code").isEqualTo("404-BOOTCAMP-01");
    }

    @Test
    void getByIdReturnsBadRequestForInvalidIdentifiers() {
        for (String id : List.of("abc", "0", "-5")) {
            webTestClient.get().uri("/bootcamps/" + id).exchange()
                    .expectStatus().isBadRequest()
                    .expectBody().jsonPath("$.errors[0].code").isEqualTo("400-BOOTCAMP-08");
        }
        verify(bootcampUseCase, never()).findById(any());
    }

    @Test
    void getByIdHidesInternalErrorDetails() {
        when(bootcampUseCase.findById(42L)).thenReturn(Mono.error(new IllegalStateException("db password leaked")));

        webTestClient.get().uri("/bootcamps/42").exchange()
                .expectStatus().is5xxServerError()
                .expectBody().jsonPath("$.errors[0].message").isEqualTo("Something went wrong, please try again");
    }

    @Test
    void documentsGetByIdAndScheduleFields() {
        webTestClient.get().uri("/v3/api-docs").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.paths['/bootcamps/{id}'].get.operationId").isEqualTo("getBootcampById")
                .jsonPath("$.paths['/bootcamps/{id}'].get.responses['200']").exists()
                .jsonPath("$.paths['/bootcamps/{id}'].get.responses['400']").exists()
                .jsonPath("$.paths['/bootcamps/{id}'].get.responses['404']").exists()
                .jsonPath("$.components.schemas.BootcampDetailResponse.properties.fechaFin").exists()
                .jsonPath("$.components.schemas.BootcampRequest.properties.horaInicio").exists()
                .jsonPath("$.components.schemas.BootcampRequest.properties.horaFin").exists()
                .jsonPath("$.components.schemas.BootcampResponse.properties.horaInicio").exists();
    }

    private static String validBody(String schedule) {
        return """
                {
                  "nombre": "Bootcamp Java",
                  "descripcion": "Formación intensiva",
                  "fechaLanzamiento": "2027-01-15",
                  "duracionDias": 30,
                  %s,
                  "capacidadIds": [1]
                }
                """.formatted(schedule);
    }

    private Bootcamp bootcamp() {
        return new Bootcamp(42L, "Bootcamp Java", "Formación intensiva",
                LocalDate.of(2027, 1, 15), 30, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L));
    }
}
