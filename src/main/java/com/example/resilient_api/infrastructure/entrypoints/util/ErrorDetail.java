package com.example.resilient_api.infrastructure.entrypoints.util;

import io.swagger.v3.oas.annotations.media.Schema;

public record ErrorDetail(
        @Schema(description = "Código específico del error", example = "400-BOOTCAMP-05")
        String code,
        @Schema(description = "Campo relacionado con el error", example = "capacidadIds")
        String param,
        @Schema(description = "Descripción legible del error", example = "El bootcamp debe asociar entre 1 y 4 capacidades.")
        String message) {
}
