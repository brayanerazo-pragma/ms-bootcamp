package com.example.resilient_api.infrastructure.entrypoints.dto;

import java.time.LocalDate;
import java.util.List;

public record BootcampListItemResponse(Long id, String nombre, String descripcion,
                                       LocalDate fechaLanzamiento, Integer duracionDias,
                                       List<CapacityResponse> capacidades) {
    public record CapacityResponse(Long id, String nombre, List<TechnologyResponse> tecnologias) {}
    public record TechnologyResponse(Long id, String nombre) {}
}
