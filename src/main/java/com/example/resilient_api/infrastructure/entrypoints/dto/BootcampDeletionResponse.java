package com.example.resilient_api.infrastructure.entrypoints.dto;

import java.util.List;

public record BootcampDeletionResponse(Long bootcampId, boolean pending, List<CapacityDeletionResponse> capacidades) {
    public record CapacityDeletionResponse(Long id, String status) {}
}
