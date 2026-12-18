package com.example.resilient_api.domain.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Getter
public enum TechnicalMessage {

    INTERNAL_ERROR("500", "Something went wrong, please try again", ""),
    INTERNAL_ERROR_IN_ADAPTERS("PRC501", "Something went wrong in adapters, please try again", ""),
    INVALID_REQUEST("400", "Bad Request, please verify data", ""),
    INVALID_PARAMETERS(INVALID_REQUEST.getCode(), "Bad Parameters, please verify data", ""),
    RESOURCE_NOT_FOUND("404", "Resource not found", ""),
    UNSUPPORTED_MEDIA_TYPE("415", "Unsupported media type", ""),
    UNSUPPORTED_OPERATION("501", "Method not supported, please try again", ""),
    BOOTCAMP_CREATED("201", "Bootcamp registrado correctamente.", ""),
    BOOTCAMP_INVALID_NAME("400-BOOTCAMP-01", "El nombre es obligatorio y no debe superar 50 caracteres.", "nombre"),
    BOOTCAMP_INVALID_DESCRIPTION("400-BOOTCAMP-02", "La descripción es obligatoria y no debe superar 100 caracteres.", "descripcion"),
    BOOTCAMP_INVALID_LAUNCH_DATE("400-BOOTCAMP-03", "La fecha de lanzamiento debe ser futura y usar el formato yyyy-MM-dd.", "fechaLanzamiento"),
    BOOTCAMP_INVALID_DURATION("400-BOOTCAMP-04", "La duración debe ser un entero positivo expresado en días.", "duracionDias"),
    BOOTCAMP_INVALID_CAPACITY_COUNT("400-BOOTCAMP-05", "El bootcamp debe asociar entre 1 y 4 capacidades.", "capacidadIds"),
    BOOTCAMP_INVALID_CAPACITY_IDS("400-BOOTCAMP-06", "Los IDs de capacidades deben ser positivos y no repetirse.", "capacidadIds"),
    BOOTCAMP_INVALID_SCHEDULE("400-BOOTCAMP-09", "horaInicio y horaFin son obligatorias, usan el formato HH:mm y horaInicio debe ser anterior a horaFin.", "horaInicio"),
    BOOTCAMP_NAME_ALREADY_EXISTS("409-BOOTCAMP-01", "Ya existe un bootcamp con ese nombre.", "nombre"),
    BOOTCAMP_ROLE_REQUIRED("403-BOOTCAMP-01", "Se requiere el rol ADMIN para registrar bootcamps.", "X-Role"),
    BOOTCAMP_LIST_ROLE_REQUIRED("403-BOOTCAMP-02", "Se requiere el rol ADMIN para listar bootcamps.", "X-Role"),
    BOOTCAMP_INVALID_LIST_QUERY("400-BOOTCAMP-07", "Los parámetros de paginación u orden son inválidos.", ""),
    BOOTCAMP_INVALID_ID("400-BOOTCAMP-08", "El ID del bootcamp debe ser un entero positivo.", "id"),
    BOOTCAMP_DELETE_ROLE_REQUIRED("403-BOOTCAMP-03", "Se requiere el rol ADMIN para eliminar bootcamps.", "X-Role"),
    BOOTCAMP_NOT_FOUND("404-BOOTCAMP-01", "El bootcamp no existe.", "id"),
    CAPACITY_NOT_FOUND("404-BOOTCAMP-02", "Alguna de las capacidades indicadas no existe.", "capacidadIds"),
    BOOTCAMP_DELETION_IN_REVIEW("409-BOOTCAMP-02", "La eliminación de capacidades fue rechazada y requiere revisión.", "id"),
    CAPACITY_SERVICE_UNAVAILABLE("503-BOOTCAMP-01", "El servicio de capacidades no está disponible.", "");

    private final String code;
    private final String message;
    private final String param;
}