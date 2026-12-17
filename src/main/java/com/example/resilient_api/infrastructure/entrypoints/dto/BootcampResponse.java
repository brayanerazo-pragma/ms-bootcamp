package com.example.resilient_api.infrastructure.entrypoints.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.util.List;

@Schema(description = "Bootcamp registrado")
public record BootcampResponse(
        @Schema(description = "Identificador generado por la base de datos", example = "42", accessMode = Schema.AccessMode.READ_ONLY)
        Long id,
        @Schema(description = "Nombre del bootcamp", example = "Bootcamp Java")
        String nombre,
        @Schema(description = "Descripción del bootcamp", example = "Formación intensiva")
        String descripcion,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        @Schema(description = "Fecha de lanzamiento", example = "2027-01-15", format = "date")
        LocalDate fechaLanzamiento,
        @Schema(description = "Duración en días", example = "30", minimum = "1")
        Integer duracionDias,
        @Schema(description = "IDs de capacidades asociados", example = "[1, 2]")
        List<Long> capacidadIds) {
}
