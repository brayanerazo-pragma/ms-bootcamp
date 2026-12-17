package com.example.resilient_api.infrastructure.entrypoints;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.model.Bootcamp;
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

    private Bootcamp bootcamp() {
        return new Bootcamp(42L, "Bootcamp Java", "Formación intensiva",
                LocalDate.of(2027, 1, 15), 30, List.of(1L));
    }
}
