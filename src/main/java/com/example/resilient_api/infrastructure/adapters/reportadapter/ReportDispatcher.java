package com.example.resilient_api.infrastructure.adapters.reportadapter;

import com.example.resilient_api.domain.usecase.ReportDeliveryUseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "report-service.delivery.enabled", matchIfMissing = true)
public class ReportDispatcher {
    private final ReportDeliveryUseCase useCase;

    @Scheduled(fixedDelayString = "${report-service.delivery.interval:PT2S}")
    public Mono<Void> dispatch() {
        return useCase.deliverPending();
    }
}
