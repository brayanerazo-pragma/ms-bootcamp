package com.example.resilient_api.domain.model;

import java.util.List;

public record Capacity(Long id, String nombre, List<Technology> tecnologias) {
    public record Technology(Long id, String nombre) {}
}
