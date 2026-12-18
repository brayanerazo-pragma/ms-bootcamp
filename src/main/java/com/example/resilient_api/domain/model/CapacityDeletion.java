package com.example.resilient_api.domain.model;

public record CapacityDeletion(Long id, Status status) {
    public enum Status { ELIMINADA, INEXISTENTE, PENDIENTE }
}
