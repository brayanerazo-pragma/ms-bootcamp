package com.example.resilient_api.infrastructure.entrypoints.util;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "Formato común de error devuelto por la API")
public record ErrorResponse(
        @Schema(description = "Código HTTP o código general del error", example = "400-BOOTCAMP-05")
        String code,
        @Schema(description = "Descripción general del error", example = "Solicitud inválida")
        String message,
        @Schema(description = "Identificador de seguimiento de la solicitud", example = "e8c2f4a1")
        String identifier,
        @Schema(description = "Instante en que se produjo el error", example = "2026-12-16T08:00:00Z", format = "date-time")
        String date,
        @Schema(description = "Detalle de los errores encontrados")
        List<ErrorDetail> errors) {
}
