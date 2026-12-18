package com.example.resilient_api.infrastructure.entrypoints.handler;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.usecase.BootcampUseCase;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampRequest;
import com.example.resilient_api.infrastructure.entrypoints.dto.BootcampListQueryParams;
import com.example.resilient_api.infrastructure.entrypoints.mapper.BootcampMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.server.ServerWebInputException;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class BootcampHandler {
    private final BootcampUseCase bootcampUseCase;
    private final BootcampMapper mapper;

    public Mono<ServerResponse> register(ServerRequest request) {
        return request.bodyToMono(BootcampRequest.class)
                .switchIfEmpty(Mono.error(new ServerWebInputException("Request body is required")))
                .map(mapper::toModel)
                .flatMap(bootcampUseCase::register)
                .map(mapper::toResponse)
                .flatMap(response -> ServerResponse.status(HttpStatus.CREATED)
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(response));
    }

    public Mono<ServerResponse> list(ServerRequest request) {
        var query = BootcampListQueryParams.from(request);
        return bootcampUseCase.list(query)
                .map(page -> mapper.toPageResponse(page, query))
                .flatMap(response -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(response));
    }

    public Mono<ServerResponse> findById(ServerRequest request) {
        return Mono.fromCallable(() -> parseId(request.pathVariable("id")))
                .flatMap(bootcampUseCase::findById)
                .map(mapper::toDetailResponse)
                .flatMap(response -> ServerResponse.ok().contentType(MediaType.APPLICATION_JSON).bodyValue(response));
    }

    public Mono<ServerResponse> delete(ServerRequest request) {
        return Mono.fromCallable(() -> parseId(request.pathVariable("id")))
                .flatMap(bootcampUseCase::delete)
                .flatMap(result -> ServerResponse.status(result.pending() ? HttpStatus.ACCEPTED : HttpStatus.OK)
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(mapper.toDeletionResponse(result)));
    }

    private static Long parseId(String value) {
        try {
            long id = Long.parseLong(value);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // Se responde con el mismo error que un ID no positivo.
        }
        throw new BusinessException(TechnicalMessage.BOOTCAMP_INVALID_ID);
    }
}
