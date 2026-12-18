package com.example.resilient_api.infrastructure.entrypoints.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

@Schema(description = "Datos requeridos para registrar un bootcamp")
public record BootcampRequest(
        @Schema(description = "Nombre único, sin distinguir mayúsculas/minúsculas; máximo 50 caracteres",
                example = "Bootcamp Java",
                requiredMode = Schema.RequiredMode.REQUIRED,
                minLength = 1,
                maxLength = 50)
        String nombre,
        @Schema(description = "Descripción; máximo 100 caracteres",
                example = "Formación intensiva",
                requiredMode = Schema.RequiredMode.REQUIRED,
                minLength = 1,
                maxLength = 100)
        String descripcion,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
        @Schema(description = "Fecha futura en formato ISO 8601 yyyy-MM-dd",
                example = "2027-01-15",
                requiredMode = Schema.RequiredMode.REQUIRED,
                format = "date")
        LocalDate fechaLanzamiento,
        @Schema(description = "Duración entera positiva expresada en días",
                example = "30",
                requiredMode = Schema.RequiredMode.REQUIRED,
                minimum = "1")
        Integer duracionDias,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
        @Schema(description = "Hora diaria de inicio HH:mm (zona America/Bogota). Opcional, pero se envia junto con horaFin y es anterior a ella. Si se omiten ambas, el bootcamp ocupa el dia completo (00:00 a 23:59)",
                example = "08:00",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                type = "string",
                pattern = "^([01][0-9]|2[0-3]):[0-5][0-9]$")
        LocalTime horaInicio,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
        @Schema(description = "Hora diaria de fin HH:mm (zona America/Bogota). Opcional, se envia junto con horaInicio y es posterior a ella. Si se omiten ambas, el bootcamp ocupa el dia completo (00:00 a 23:59)",
                example = "12:00",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED,
                type = "string",
                pattern = "^([01][0-9]|2[0-3]):[0-5][0-9]$")
        LocalTime horaFin,
        @ArraySchema(
                arraySchema = @Schema(
                        description = "Entre 1 y 4 IDs numéricos positivos y no repetidos. La existencia se valida en una HU posterior.",
                        example = "[1, 2]",
                        requiredMode = Schema.RequiredMode.REQUIRED),
                schema = @Schema(type = "integer", format = "int64", minimum = "1"),
                minItems = 1,
                maxItems = 4,
                uniqueItems = true)
        List<Long> capacidadIds) {
}
