package com.example.resilient_api.infrastructure.adapters.capacityadapter;

import java.util.List;

public record CapacityDeletionClientDto(String operationId, Boolean pending, List<ResultDto> results) {
    public record ResultDto(Long id, String status) {}
}
