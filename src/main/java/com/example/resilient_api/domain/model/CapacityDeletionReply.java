package com.example.resilient_api.domain.model;

import java.util.List;

public record CapacityDeletionReply(Outcome outcome, List<CapacityDeletion> capacidades) {
    public enum Outcome { COMPLETED, PENDING, CONFLICT }

    public CapacityDeletionReply {
        capacidades = List.copyOf(capacidades);
    }

    public static CapacityDeletionReply pending(List<Long> ids) {
        return new CapacityDeletionReply(Outcome.PENDING, ids.stream()
                .map(id -> new CapacityDeletion(id, CapacityDeletion.Status.PENDIENTE)).toList());
    }
}
