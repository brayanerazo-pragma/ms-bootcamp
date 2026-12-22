package com.example.resilient_api.domain.usecase;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampReport;
import com.example.resilient_api.domain.spi.ReportGateway;
import com.example.resilient_api.domain.spi.ReportOutboxPort;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ReportDeliveryUseCaseTest {
    private final ReportOutboxPort outbox = mock(ReportOutboxPort.class);
    private final ReportGateway gateway = mock(ReportGateway.class);

    private static BootcampReport report(long id) {
        return new BootcampReport(new Bootcamp(id, "B" + id, "B", LocalDate.of(2027, 1, 15), 1,
                LocalTime.of(8, 0), LocalTime.of(12, 0), List.of(1L)), List.of());
    }

    @Test
    void removesDeliveredReportsAndKeepsFailedOnesWithoutStoppingTheBatch() {
        BootcampReport failing = report(1L);
        BootcampReport delivered = report(2L);
        when(outbox.findDue(20)).thenReturn(Flux.just(failing, delivered));
        when(gateway.send(failing)).thenReturn(Mono.error(new IllegalStateException("down")));
        when(gateway.send(delivered)).thenReturn(Mono.empty());
        when(outbox.markFailed(1L)).thenReturn(Mono.empty());
        when(outbox.markDelivered(2L)).thenReturn(Mono.empty());

        StepVerifier.create(new ReportDeliveryUseCase(outbox, gateway).deliverPending()).verifyComplete();

        verify(outbox).markFailed(1L);
        verify(outbox, never()).markDelivered(1L);
        verify(outbox).markDelivered(2L);
    }
}
