package com.example.resilient_api.domain.spi;

import com.example.resilient_api.domain.model.Capacity;
import reactor.core.publisher.Mono;

import java.util.List;

public interface CapacityGateway {
    Mono<List<Capacity>> findByIds(List<Long> ids);
}
