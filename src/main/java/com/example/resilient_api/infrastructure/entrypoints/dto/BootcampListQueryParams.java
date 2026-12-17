package com.example.resilient_api.infrastructure.entrypoints.dto;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.model.BootcampListQuery;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.server.ServerRequest;

import java.util.Locale;

public final class BootcampListQueryParams {
    private BootcampListQueryParams() {}

    public static BootcampListQuery from(ServerRequest request) {
        MultiValueMap<String, String> params = request.queryParams();
        if (params.values().stream().anyMatch(values -> values.size() > 1)) {
            throw invalid();
        }
        try {
            int page = Integer.parseInt(value(params, "page", "0"));
            int size = Integer.parseInt(value(params, "size", "10"));
            if (page < 0 || size < 1 || size > 100) {
                throw invalid();
            }
            BootcampListQuery.SortBy sort = switch (value(params, "sortBy", "nombre")) {
                case "nombre" -> BootcampListQuery.SortBy.NOMBRE;
                case "cantidadCapacidades" -> BootcampListQuery.SortBy.CANTIDAD_CAPACIDADES;
                default -> throw invalid();
            };
            BootcampListQuery.Direction direction = BootcampListQuery.Direction.valueOf(
                    value(params, "direction", "ASC").toUpperCase(Locale.ROOT));
            return new BootcampListQuery(page, size, sort, direction);
        } catch (IllegalArgumentException ex) {
            throw invalid();
        }
    }

    private static String value(MultiValueMap<String, String> params, String key, String fallback) {
        return params.getFirst(key) == null ? fallback : params.getFirst(key);
    }

    private static BusinessException invalid() {
        return new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_LIST_QUERY);
    }
}
