package com.example.resilient_api.domain.model;

import java.util.List;

/**
 * Eliminación de un bootcamp ya borrado localmente cuyas capacidades exclusivas
 * siguen pendientes de eliminar en ms-capacidad.
 */
public record BootcampDeletion(Long bootcampId, String operationKey, List<Long> capacidadIds, boolean inReview) {
    public BootcampDeletion {
        capacidadIds = List.copyOf(capacidadIds);
    }
}
