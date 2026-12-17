package com.example.resilient_api.infrastructure.adapters.capacityadapter;

import java.util.List;

public record CapacityDeletionClientDto(String operationId, boolean pending, List<ResultDto> results) {
    public record ResultDto(Long id, String status) {}
}
