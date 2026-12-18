package com.example.resilient_api.infrastructure.entrypoints.config;

import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampDeletionResponse;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampDetailResponse;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampRequest;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampResponse;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampPageResponse;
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
import io.swagger.v3.oas.models.media.IntegerSchema;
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
                        .description("API para registrar, listar, consultar y eliminar bootcamps. No implementa autenticación; las rutas validan X-Role como control declarativo de rol."));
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
            converters.read(BootcampDetailResponse.class).forEach(openApi.getComponents()::addSchemas);
            converters.readAll(BootcampPageResponse.class).forEach(openApi.getComponents()::addSchemas);
            converters.readAll(BootcampDeletionResponse.class).forEach(openApi.getComponents()::addSchemas);
            converters.read(ErrorResponse.class).forEach(openApi.getComponents()::addSchemas);
            converters.read(ErrorDetail.class).forEach(openApi.getComponents()::addSchemas);
            openApi.path("/bootcamps", new PathItem().post(registerBootcampOperation()).get(listBootcampsOperation()));
            openApi.path("/bootcamps/{id}", new PathItem().get(getBootcampOperation()).delete(deleteBootcampOperation()));
        };
    }

    private Operation getBootcampOperation() {
        return new Operation()
                .operationId("getBootcampById")
                .tags(List.of("Bootcamps"))
                .summary("Consultar un bootcamp por ID")
                .description("""
                        Devuelve las fechas y el horario diario del bootcamp para que otros servicios (ms-persona)
                        validen inscripciones sin solapamientos. fechaFin es derivada: fechaLanzamiento + duracionDias - 1,
                        ambos días incluidos. Las horas se interpretan en America/Bogota. Consulta entre servicios:
                        no exige X-Role.
                        """)
                .addParametersItem(new Parameter().name("id").in("path").required(true)
                        .description("ID del bootcamp, entero positivo.")
                        .schema(new IntegerSchema().format("int64").minimum(java.math.BigDecimal.ONE)))
                .responses(new ApiResponses()
                        .addApiResponse("200", new ApiResponse().description("Bootcamp encontrado")
                                .content(json(new Schema<>().$ref("#/components/schemas/BootcampDetailResponse"),
                                        "Bootcamp", Map.of("id", 42, "nombre", "Bootcamp Java",
                                                "fechaLanzamiento", "2027-01-15", "duracionDias", 30,
                                                "fechaFin", "2027-02-13", "horaInicio", "08:00", "horaFin", "12:00"))))
                        .addApiResponse("400", errorResponse("ID inválido", "Solicitud inválida",
                                "400-BOOTCAMP-08", "id", "El ID del bootcamp debe ser un entero positivo."))
                        .addApiResponse("404", errorResponse("El bootcamp no existe", "No encontrado",
                                "404-BOOTCAMP-01", "id", "El bootcamp no existe."))
                        .addApiResponse("500", errorResponse("Error interno", "Error interno",
                                "500", null, "Something went wrong, please try again")));
    }

    private Operation deleteBootcampOperation() {
        Map<String, Object> completed = Map.of("bootcampId", 1, "pending", false,
                "capacidades", List.of(Map.of("id", 2, "status", "ELIMINADA"), Map.of("id", 3, "status", "INEXISTENTE")));
        Map<String, Object> pending = Map.of("bootcampId", 1, "pending", true,
                "capacidades", List.of(Map.of("id", 2, "status", "PENDIENTE")));
        return new Operation()
                .operationId("deleteBootcamp")
                .tags(List.of("Bootcamps"))
                .summary("Eliminar un bootcamp")
                .description("""
                        Elimina el bootcamp y sus asociaciones en una transacción local. Después pide a ms-capacidad
                        eliminar las capacidades exclusivas (las que ningún otro bootcamp usa) con una Idempotency-Key
                        propia; ms-capacidad elimina a su vez las tecnologías que quedan sin uso. Las capacidades
                        compartidas se conservan.
                        No hay atomicidad distribuida: si ms-capacidad no termina, la respuesta es 202 y la parte
                        pendiente se guarda. Repetir el mismo DELETE retoma el pendiente con la misma clave e IDs
                        hasta obtener 200. Si ms-capacidad rechaza la operación, el pendiente queda en revisión (409).
                        Requiere X-Role: ADMIN; esta cabecera no autentica al consumidor.
                        """)
                .addParametersItem(new Parameter().name("X-Role").in("header").required(true)
                        .description("Control declarativo de rol; no autentica al consumidor.")
                        .schema(new StringSchema()._enum(List.of("ADMIN"))))
                .addParametersItem(new Parameter().name("id").in("path").required(true)
                        .description("ID del bootcamp, entero positivo.")
                        .schema(new IntegerSchema().format("int64").minimum(java.math.BigDecimal.ONE)))
                .responses(new ApiResponses()
                        .addApiResponse("200", new ApiResponse()
                                .description("Bootcamp eliminado y eliminación de capacidades terminada (o sin capacidades exclusivas).")
                                .content(json(new Schema<>().$ref("#/components/schemas/BootcampDeletionResponse"),
                                        "Terminada", completed)))
                        .addApiResponse("202", new ApiResponse()
                                .description("Bootcamp eliminado; la eliminación de capacidades sigue pendiente. Repetir el DELETE.")
                                .content(json(new Schema<>().$ref("#/components/schemas/BootcampDeletionResponse"),
                                        "Pendiente", pending)))
                        .addApiResponse("400", errorResponse("ID inválido", "Solicitud inválida",
                                "400-BOOTCAMP-08", "id", "El ID del bootcamp debe ser un entero positivo."))
                        .addApiResponse("403", errorResponse("Cabecera de rol inválida o ausente", "Acceso denegado",
                                "403-BOOTCAMP-03", "X-Role", "Se requiere el rol ADMIN para eliminar bootcamps."))
                        .addApiResponse("404", errorResponse("El bootcamp no existe ni tiene una eliminación pendiente",
                                "No encontrado", "404-BOOTCAMP-01", "id", "El bootcamp no existe."))
                        .addApiResponse("409", errorResponse("ms-capacidad rechazó la eliminación; requiere revisión",
                                "Conflicto", "409-BOOTCAMP-02", "id",
                                "La eliminación de capacidades fue rechazada y requiere revisión."))
                        .addApiResponse("500", errorResponse("Error interno", "Error interno",
                                "500", null, "Something went wrong, please try again")));
    }

    private Operation listBootcampsOperation() {
        return new Operation()
                .operationId("listBootcamps")
                .tags(List.of("Bootcamps"))
                .summary("Listar bootcamps")
                .description("""
                        Pagina y ordena los bootcamps antes de consultar sus capacidades.
                        El desempate siempre es por id ascendente. La cantidad considera las asociaciones
                        almacenadas, incluso si una capacidad ya no existe; esas capacidades se omiten.
                        Una falla del servicio de capacidades produce 503 sin resultados parciales.
                        Requiere X-Role: ADMIN; esta cabecera no autentica al consumidor.
                        """)
                .addParametersItem(new Parameter().name("X-Role").in("header").required(true)
                        .description("Control declarativo de rol; no autentica al consumidor.")
                        .schema(new StringSchema()._enum(List.of("ADMIN"))))
                .addParametersItem(new Parameter().name("page").in("query").description("Página desde cero.")
                        .schema(new IntegerSchema().minimum(java.math.BigDecimal.ZERO)._default(0)))
                .addParametersItem(new Parameter().name("size").in("query").description("Elementos por página, entre 1 y 100.")
                        .schema(new IntegerSchema().minimum(java.math.BigDecimal.ONE)
                                .maximum(java.math.BigDecimal.valueOf(100))._default(10)))
                .addParametersItem(new Parameter().name("sortBy").in("query")
                        .description("Campo por el que se ordena.")
                        .schema(new StringSchema()._enum(List.of("nombre", "cantidadCapacidades"))._default("nombre")))
                .addParametersItem(new Parameter().name("direction").in("query")
                        .description("Dirección del orden, sin distinguir mayúsculas.")
                        .schema(new StringSchema().pattern("^([aA][sS][cC]|[dD][eE][sS][cC])$")._default("ASC")))
                .responses(new ApiResponses()
                        .addApiResponse("200", new ApiResponse().description("Página de bootcamps; content puede estar vacío.")
                                .content(json(new Schema<>().$ref("#/components/schemas/BootcampPageResponse"),
                                        "Página", Map.of(
                                                "content", List.of(Map.of("id", 1, "nombre", "Java",
                                                        "descripcion", "Formación", "fechaLanzamiento", "2027-01-15",
                                                        "duracionDias", 30, "fechaFin", "2027-02-13",
                                                        "horaInicio", "08:00", "horaFin", "12:00", "capacidades", List.of(Map.of(
                                                                "id", 2, "nombre", "Backend", "tecnologias",
                                                                List.of(Map.of("id", 3, "nombre", "Java")))))),
                                                "totalElements", 1, "totalPages", 1, "page", 0,
                                                "size", 10, "sortBy", "nombre", "direction", "ASC"))))
                        .addApiResponse("400", errorResponse("Parámetros inválidos", "Solicitud inválida",
                                "400-BOOTCAMP-07", null, "Los parámetros de paginación u orden son inválidos."))
                        .addApiResponse("403", errorResponse("Cabecera de rol inválida o ausente", "Acceso denegado",
                                "403-BOOTCAMP-02", "X-Role", "Se requiere el rol ADMIN para listar bootcamps."))
                        .addApiResponse("503", errorResponse("Servicio de capacidades no disponible", "Servicio no disponible",
                                "503-BOOTCAMP-01", null, "El servicio de capacidades no está disponible."))
                        .addApiResponse("500", errorResponse("Error interno", "Error interno",
                                "500", null, "Something went wrong, please try again")));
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
                        horaInicio y horaFin son opcionales y se envían juntas (HH:mm, zona America/Bogota, sin conversión);
                        horaInicio debe ser anterior a horaFin y, si se omiten ambas, el bootcamp ocupa el día completo
                        (00:00 a 23:59). fechaFin no se envía: se calcula como
                        fechaLanzamiento + duracionDias - 1 (ambos días incluidos).
                        Se aceptan entre 1 y 4 IDs de capacidades positivos y no repetidos; todos deben existir en
                        ms-capacidad (404 si alguno no existe, 503 si ese servicio no responde).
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
                                        "horaInicio", "08:00",
                                        "horaFin", "12:00",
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
                                                "fechaFin", "2027-02-13",
                                                "horaInicio", "08:00",
                                                "horaFin", "12:00",
                                                "capacidadIds", List.of(1, 2)))))
                        .addApiResponse("400", errorResponse(
                                "Solicitud inválida: datos requeridos, formato, fecha, duración, horario o IDs de capacidades no válidos",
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
                        .addApiResponse("404", errorResponse(
                                "Alguna de las capacidades indicadas no existe en ms-capacidad",
                                "No encontrado",
                                "404-BOOTCAMP-02",
                                "capacidadIds",
                                "Alguna de las capacidades indicadas no existe."))
                        .addApiResponse("409", errorResponse(
                                "Ya existe un bootcamp con el mismo nombre",
                                "Conflicto",
                                "409-BOOTCAMP-01",
                                "nombre",
                                "Ya existe un bootcamp con ese nombre."))
                        .addApiResponse("503", errorResponse("Servicio de capacidades no disponible", "Servicio no disponible",
                                "503-BOOTCAMP-01", null, "El servicio de capacidades no está disponible."))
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
