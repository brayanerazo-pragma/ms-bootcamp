package com.example.resilient_api.infrastructure.entrypoints.dto;

import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public record BootcampListItemResponse(Long id, String nombre, String descripcion,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
                                       LocalDate fechaLanzamiento,
                                       Integer duracionDias,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd")
                                       LocalDate fechaFin,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
                                       LocalTime horaInicio,
                                       @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "HH:mm")
                                       LocalTime horaFin,
                                       List<CapacityResponse> capacidades) {
    public record CapacityResponse(Long id, String nombre, List<TechnologyResponse> tecnologias) {}
    public record TechnologyResponse(Long id, String nombre) {}
}
