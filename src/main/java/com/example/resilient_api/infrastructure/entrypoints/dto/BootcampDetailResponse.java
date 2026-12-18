package com.example.resilient_api.infrastructure.entrypoints.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalTime;

@Schema(description = "Fechas y horario diario de un bootcamp, para validar inscripciones sin solapamientos")
public record BootcampDetailResponse(
        @Schema(description = "Identificador del bootcamp", example = "42")
        Long id,
        @Schema(description = "Nombre del bootcamp", example = "Bootcamp Java")
        String nombre,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        @Schema(description = "Fecha de lanzamiento (primer día)", example = "2027-01-15", format = "date")
        LocalDate fechaLanzamiento,
        @Schema(description = "Duración en días", example = "30", minimum = "1")
        Integer duracionDias,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        @Schema(description = "Último día, incluido: fechaLanzamiento + duracionDias - 1", example = "2027-02-13", format = "date")
        LocalDate fechaFin,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
        @Schema(description = "Hora diaria de inicio (America/Bogota)", example = "08:00", type = "string")
        LocalTime horaInicio,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
        @Schema(description = "Hora diaria de fin (America/Bogota)", example = "12:00", type = "string")
        LocalTime horaFin) {
}
