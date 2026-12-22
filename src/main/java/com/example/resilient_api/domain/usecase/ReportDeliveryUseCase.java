package com.example.resilient_api.domain.usecase;

import com.example.resilient_api.domain.spi.ReportGateway;
import com.example.resilient_api.domain.spi.ReportOutboxPort;
import reactor.core.publisher.Mono;

public class ReportDeliveryUseCase {
    private static final int BATCH_SIZE = 20;

    private final ReportOutboxPort outbox;
    private final ReportGateway reportGateway;

    public ReportDeliveryUseCase(ReportOutboxPort outbox, ReportGateway reportGateway) {
        this.outbox = outbox;
        this.reportGateway = reportGateway;
    }

    public Mono<Void> deliverPending() {
        return outbox.findDue(BATCH_SIZE)
                .concatMap(report -> reportGateway.send(report)
                        .then(Mono.defer(() -> outbox.markDelivered(report.bootcamp().id())))
                        .onErrorResume(error -> outbox.markFailed(report.bootcamp().id())))
                .then();
    }
}
