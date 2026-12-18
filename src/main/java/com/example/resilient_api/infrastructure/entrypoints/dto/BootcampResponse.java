package com.example.resilient_api.infrastructure.entrypoints.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalTime;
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
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        @Schema(description = "Último día del bootcamp, incluido: fechaLanzamiento + duracionDias - 1", example = "2027-02-13", format = "date")
        LocalDate fechaFin,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
        @Schema(description = "Hora diaria de inicio (America/Bogota)", example = "08:00", type = "string")
        LocalTime horaInicio,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
        @Schema(description = "Hora diaria de fin (America/Bogota)", example = "12:00", type = "string")
        LocalTime horaFin,
        @Schema(description = "IDs de capacidades asociados", example = "[1, 2]")
        List<Long> capacidadIds) {
}
