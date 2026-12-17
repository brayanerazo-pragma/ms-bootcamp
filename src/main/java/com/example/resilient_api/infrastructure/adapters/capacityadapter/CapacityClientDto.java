package com.example.resilient_api.infrastructure.adapters.capacityadapter;

import java.util.List;

public record CapacityClientDto(Long id, String nombre, List<TechnologyDto> tecnologias) {
    public record TechnologyDto(Long id, String nombre) {}
}
