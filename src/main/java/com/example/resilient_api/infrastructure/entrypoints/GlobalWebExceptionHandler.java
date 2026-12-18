package com.example.resilient_api.infrastructure.entrypoints;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.exceptions.TechnicalException;
import com.example.resilient_api.infrastructure.entrypoints.util.ErrorDetail;
import com.example.resilient_api.infrastructure.entrypoints.util.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
@Slf4j
public class GlobalWebExceptionHandler implements WebExceptionHandler {
    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable exception) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(exception);
        }

        String identifier = exchange.getRequest().getHeaders().getFirst("x-message-id");
        if (identifier == null || identifier.isBlank()) {
            identifier = exchange.getRequest().getId();
        }

        ErrorDetails details = detailsFor(exception);
        if (details.status() == HttpStatus.INTERNAL_SERVER_ERROR) {
            log.error("Unhandled WebFlux error for request {} ({})", identifier, exception.getClass().getName());
        }

        ErrorResponse body = new ErrorResponse(
                details.code(),
                details.message().getMessage(),
                identifier,
                Instant.now().toString(),
                List.of(new ErrorDetail(
                        details.message().getCode(),
                        details.message().getParam(),
                        details.message().getMessage())));

        exchange.getResponse().setStatusCode(details.status());
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return Mono.fromCallable(() -> objectMapper.writeValueAsBytes(body))
                .map(bytes -> exchange.getResponse().bufferFactory().wrap(bytes))
                .flatMap(buffer -> exchange.getResponse().writeWith(Mono.just(buffer)));
    }

    private ErrorDetails detailsFor(Throwable exception) {
        if (exception instanceof BusinessException businessException) {
            TechnicalMessage message = businessException.getTechnicalMessage();
            HttpStatus status = switch (message) {
                case BOOTCAMP_NAME_ALREADY_EXISTS, BOOTCAMP_DELETION_IN_REVIEW -> HttpStatus.CONFLICT;
                case BOOTCAMP_ROLE_REQUIRED, BOOTCAMP_LIST_ROLE_REQUIRED, BOOTCAMP_DELETE_ROLE_REQUIRED ->
                        HttpStatus.FORBIDDEN;
                case BOOTCAMP_NOT_FOUND, CAPACITY_NOT_FOUND -> HttpStatus.NOT_FOUND;
                default -> HttpStatus.BAD_REQUEST;
            };
            return new ErrorDetails(status, message);
        }
        if (exception instanceof TechnicalException technicalException
                && technicalException.getTechnicalMessage() == TechnicalMessage.CAPACITY_SERVICE_UNAVAILABLE) {
            log.warn("Capacity service request failed: {}", exception.getClass().getName());
            return new ErrorDetails(HttpStatus.SERVICE_UNAVAILABLE, TechnicalMessage.CAPACITY_SERVICE_UNAVAILABLE);
        }
        if (exception instanceof DataIntegrityViolationException) {
            return new ErrorDetails(HttpStatus.CONFLICT, TechnicalMessage.BOOTCAMP_NAME_ALREADY_EXISTS);
        }
        if (exception instanceof ServerWebInputException) {
            return new ErrorDetails(HttpStatus.BAD_REQUEST, TechnicalMessage.INVALID_REQUEST);
        }
        if (exception instanceof ResponseStatusException statusException) {
            HttpStatusCode status = statusException.getStatusCode();
            TechnicalMessage message = switch (status.value()) {
                case 404 -> TechnicalMessage.RESOURCE_NOT_FOUND;
                case 415 -> TechnicalMessage.UNSUPPORTED_MEDIA_TYPE;
                case 400 -> TechnicalMessage.INVALID_REQUEST;
                default -> status.is4xxClientError()
                        ? TechnicalMessage.INVALID_REQUEST
                        : TechnicalMessage.INTERNAL_ERROR;
            };
            return new ErrorDetails(status, Integer.toString(status.value()), message);
        }
        return new ErrorDetails(HttpStatus.INTERNAL_SERVER_ERROR, TechnicalMessage.INTERNAL_ERROR);
    }

    private record ErrorDetails(HttpStatusCode status, String code, TechnicalMessage message) {
        private ErrorDetails(HttpStatusCode status, TechnicalMessage message) {
            this(status, message.getCode(), message);
        }
    }
}
