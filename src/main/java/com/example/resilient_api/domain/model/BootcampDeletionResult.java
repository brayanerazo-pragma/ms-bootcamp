package com.example.resilient_api.domain.model;

import java.util.List;

public record BootcampDeletionResult(Long bootcampId, boolean pending, List<CapacityDeletion> capacidades) {
    public BootcampDeletionResult {
        capacidades = List.copyOf(capacidades);
    }
}
