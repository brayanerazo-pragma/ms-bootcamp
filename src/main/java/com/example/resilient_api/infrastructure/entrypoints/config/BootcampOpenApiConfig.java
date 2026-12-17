package com.example.resilient_api.infrastructure.entrypoints.config;

import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampRequest;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampResponse;
import com.example.resilient_api.infrastructure.entrypoints.util.ErrorDetail;
import com.example.resilient_api.infrastructure.entrypoints.util.ErrorResponse;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.examples.Example;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Map;

@Configuration
public class BootcampOpenApiConfig {
    private static final String JSON = org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

    @Bean
    public OpenAPI bootcampOpenApiDefinition() {
        return new OpenAPI()
                .components(new Components())
                .info(new Info()
                        .title("ms-bootcamp API")
                        .version("1.0.0")
                        .description("API para registrar bootcamps. No implementa autenticación; el endpoint de registro valida la cabecera X-Role como control declarativo de rol."));
    }

    @Bean
    public OpenApiCustomizer bootcampOpenApiCustomizer() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }

            ModelConverters converters = ModelConverters.getInstance();
            converters.read(BootcampRequest.class).forEach(openApi.getComponents()::addSchemas);
            converters.read(BootcampResponse.class).forEach(openApi.getComponents()::addSchemas);
            converters.read(ErrorResponse.class).forEach(openApi.getComponents()::addSchemas);
            converters.read(ErrorDetail.class).forEach(openApi.getComponents()::addSchemas);
            openApi.path("/bootcamps", new PathItem().post(registerBootcampOperation()));
        };
    }

    private Operation registerBootcampOperation() {
        return new Operation()
                .operationId("registerBootcamp")
                .tags(List.of("Bootcamps"))
                .summary("Registrar un bootcamp")
                .description("""
                        Registra un bootcamp y devuelve el recurso creado.
                        El nombre y la descripción se recortan; el nombre es único sin distinguir mayúsculas/minúsculas.
                        La fecha de lanzamiento debe ser posterior a la fecha actual.
                        Se aceptan entre 1 y 4 IDs de capacidades positivos y no repetidos; actualmente se guardan
                        como referencias y no se consulta su existencia en ms-capacidad.
                        Requiere la cabecera X-Role con valor ADMIN. Esta comprobación de rol no autentica al emisor
                        ni sustituye un mecanismo de autenticación.
                        """)
                .addParametersItem(new Parameter()
                        .name("X-Role")
                        .in("header")
                        .required(true)
                        .description("Rol requerido para esta ruta. Es un control por cabecera, no un mecanismo de autenticación.")
                        .schema(new StringSchema()._enum(List.of("ADMIN"))._default("ADMIN")))
                .requestBody(new RequestBody()
                        .description("Datos del bootcamp. Los campos de texto se recortan antes de guardarse.")
                        .required(true)
                        .content(json(new Schema<>().$ref("#/components/schemas/BootcampRequest"),
                                "Bootcamp Java",
                                Map.of(
                                        "nombre", "Bootcamp Java",
                                        "descripcion", "Formación intensiva",
                                        "fechaLanzamiento", "2027-01-15",
                                        "duracionDias", 30,
                                        "capacidadIds", List.of(1, 2)))))
                .responses(new ApiResponses()
                        .addApiResponse("201", new ApiResponse()
                                .description("Bootcamp creado")
                                .content(json(new Schema<>().$ref("#/components/schemas/BootcampResponse"),
                                        "Bootcamp registrado",
                                        Map.of(
                                                "id", 42,
                                                "nombre", "Bootcamp Java",
                                                "descripcion", "Formación intensiva",
                                                "fechaLanzamiento", "2027-01-15",
                                                "duracionDias", 30,
                                                "capacidadIds", List.of(1, 2)))))
                        .addApiResponse("400", errorResponse(
                                "Solicitud inválida: datos requeridos, formato, fecha, duración o IDs de capacidades no válidos",
                                "Solicitud inválida",
                                "400-BOOTCAMP-05",
                                "capacidadIds",
                                "El bootcamp debe asociar entre 1 y 4 capacidades."))
                        .addApiResponse("403", errorResponse(
                                "Cabecera X-Role ausente, inválida o no autorizada",
                                "Acceso denegado",
                                "403-BOOTCAMP-01",
                                "X-Role",
                                "Se requiere el rol ADMIN para registrar bootcamps."))
                        .addApiResponse("409", errorResponse(
                                "Ya existe un bootcamp con el mismo nombre",
                                "Conflicto",
                                "409-BOOTCAMP-01",
                                "nombre",
                                "Ya existe un bootcamp con ese nombre."))
                        .addApiResponse("415", errorResponse(
                                "El tipo de contenido de la solicitud no es application/json",
                                "Tipo de contenido no soportado",
                                "415",
                                null,
                                "Unsupported Media Type"))
                        .addApiResponse("500", errorResponse(
                                "Error interno; el detalle técnico no se expone",
                                "Error interno",
                                "500",
                                null,
                                "Something went wrong, please try again")));
    }

    private ApiResponse errorResponse(
            String description,
            String message,
            String errorCode,
            String parameter,
            String detailMessage) {
        return new ApiResponse()
                .description(description)
                .content(json(new Schema<>().$ref("#/components/schemas/ErrorResponse"),
                        "Error",
                        Map.of(
                                "code", errorCode,
                                "message", message,
                                "identifier", "request-id",
                                "date", "2026-12-16T08:00:00Z",
                                "errors", List.of(Map.of(
                                        "code", errorCode,
                                        "param", parameter == null ? "" : parameter,
                                        "message", detailMessage)))));
    }

    private Content json(Schema<?> schema, String exampleName, Object exampleValue) {
        return new Content().addMediaType(JSON, new MediaType()
                .schema(schema)
                .addExamples(exampleName, new Example().summary(exampleName).value(exampleValue)));
    }
}
