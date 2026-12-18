package com.example.resilient_api.domain.usecase;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDeletion;
import com.example.resilient_api.domain.model.BootcampDeletionResult;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.BootcampPage;
import com.example.resilient_api.domain.model.Capacity;
import com.example.resilient_api.domain.model.CapacityDeletion;
import com.example.resilient_api.domain.model.CapacityDeletionReply;
import com.example.resilient_api.domain.spi.BootcampPersistencePort;
import com.example.resilient_api.domain.spi.CapacityGateway;
import com.example.resilient_api.domain.spi.ReportGateway;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class BootcampUseCaseTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-16T00:00:00Z"),
            ZoneOffset.UTC);

    @Mock
    private BootcampPersistencePort persistencePort;

    @Mock
    private CapacityGateway capacityGateway;

    @Mock
    private ReportGateway reportGateway;

    private BootcampUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new BootcampUseCase(persistencePort, CLOCK, capacityGateway, reportGateway);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 4})
    void registersBootcampWithAllowedCapacityCount(int capacityCount) {
        stubSuccessfulPersistence();
        List<Long> capacityIds = java.util.stream.LongStream.rangeClosed(1, capacityCount).boxed().toList();

        StepVerifier.create(useCase.register(bootcamp(capacityIds)))
                .assertNext(saved -> {
                    assertThat(saved.nombre()).isEqualTo("Bootcamp Java");
                    assertThat(saved.descripcion()).isEqualTo("Formación intensiva");
                    assertThat(saved.duracionDias()).isEqualTo(30);
                    assertThat(saved.capacidadIds()).containsExactlyElementsOf(capacityIds);
                })
                .verifyComplete();
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 5})
    void rejectsCapacityCountOutsideAllowedRange(int capacityCount) {
        List<Long> capacityIds = java.util.stream.LongStream.rangeClosed(1, capacityCount).boxed().toList();

        expectBusinessError(bootcamp(capacityIds), TechnicalMessage.BOOTCAMP_INVALID_CAPACITY_COUNT);
    }

    @Test
    void rejectsRepeatedCapacityIds() {
        expectBusinessError(bootcamp(List.of(1L, 1L)), TechnicalMessage.BOOTCAMP_INVALID_CAPACITY_IDS);
    }

    @Test
    void rejectsNonPositiveCapacityIds() {
        expectBusinessError(bootcamp(List.of(0L)), TechnicalMessage.BOOTCAMP_INVALID_CAPACITY_IDS);
    }

    @Test
    void rejectsLaunchDateThatIsNotFuture() {
        Bootcamp bootcamp = new Bootcamp(null, "Bootcamp Java", "Formación intensiva",
                java.time.LocalDate.of(2026, 12, 16), 30, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L));

        expectBusinessError(bootcamp, TechnicalMessage.BOOTCAMP_INVALID_LAUNCH_DATE);
    }

    @Test
    void rejectsInvalidDuration() {
        Bootcamp bootcamp = new Bootcamp(null, "Bootcamp Java", "Formación intensiva",
                java.time.LocalDate.of(2027, 1, 15), 0, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L));

        expectBusinessError(bootcamp, TechnicalMessage.BOOTCAMP_INVALID_DURATION);
    }

    @Test
    void trimsNamesAndDescriptionsBeforeCheckingUniquenessAndSaving() {
        stubSuccessfulPersistence();
        Bootcamp bootcamp = new Bootcamp(null, "  Bootcamp Java  ", "  Formación intensiva  ",
                java.time.LocalDate.of(2027, 1, 15), 30, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L));

        StepVerifier.create(useCase.register(bootcamp))
                .assertNext(saved -> {
                    assertThat(saved.nombre()).isEqualTo("Bootcamp Java");
                    assertThat(saved.descripcion()).isEqualTo("Formación intensiva");
                })
                .verifyComplete();
        verify(persistencePort).existsByNombreIgnoreCase("Bootcamp Java");
    }

    @Test
    void rejectsNameAlreadyInUseIgnoringCase() {
        when(persistencePort.existsByNombreIgnoreCase("Bootcamp Java")).thenReturn(Mono.just(true));

        expectBusinessError(bootcamp(List.of(1L)), TechnicalMessage.BOOTCAMP_NAME_ALREADY_EXISTS);
    }

    @Test
    void rejectsNamesLongerThanFiftyCharacters() {
        Bootcamp bootcamp = new Bootcamp(null, "n".repeat(51), "Descripción",
                java.time.LocalDate.of(2027, 1, 15), 30, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L));

        expectBusinessError(bootcamp, TechnicalMessage.BOOTCAMP_INVALID_NAME);
    }

    @Test
    void rejectsDescriptionsLongerThanOneHundredCharacters() {
        Bootcamp bootcamp = new Bootcamp(null, "Bootcamp Java", "d".repeat(101),
                java.time.LocalDate.of(2027, 1, 15), 30, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L));

        expectBusinessError(bootcamp, TechnicalMessage.BOOTCAMP_INVALID_DESCRIPTION);
    }

    @Test
    void enrichesPageWithDeduplicatedCapacitiesAndOmitsMissingIds() {
        var query = new BootcampListQuery(0, 10, BootcampListQuery.SortBy.NOMBRE, BootcampListQuery.Direction.ASC);
        Bootcamp first = new Bootcamp(1L, "A", "A", java.time.LocalDate.of(2027, 1, 15), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L, 2L));
        Bootcamp second = new Bootcamp(2L, "B", "B", java.time.LocalDate.of(2027, 1, 15), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L));
        var capacity = new Capacity(1L, "Backend", List.of(new Capacity.Technology(9L, "Java")));
        when(persistencePort.findPage(query)).thenReturn(Mono.just(new BootcampPage(List.of(first, second), 2)));
        when(capacityGateway.findByIds(List.of(1L, 2L))).thenReturn(Mono.just(List.of(capacity)));

        StepVerifier.create(useCase.list(query))
                .assertNext(page -> {
                    assertThat(page.totalElements()).isEqualTo(2);
                    assertThat(page.content()).hasSize(2);
                    assertThat(page.content().get(0).capacidades()).containsExactly(capacity);
                    assertThat(page.content().get(1).capacidades()).containsExactly(capacity);
                }).verifyComplete();
    }

    @Test
    void emptyPageDoesNotCallCapacityService() {
        var query = new BootcampListQuery(2, 10, BootcampListQuery.SortBy.NOMBRE, BootcampListQuery.Direction.ASC);
        when(persistencePort.findPage(query)).thenReturn(Mono.just(new BootcampPage(List.of(), 3)));
        StepVerifier.create(useCase.list(query))
                .assertNext(page -> assertThat(page.content()).isEmpty()).verifyComplete();
        verifyNoInteractions(capacityGateway);
    }

    @Test
    void deletesBootcampAndItsExclusiveCapacities() {
        var deleted = List.of(new CapacityDeletion(5L, CapacityDeletion.Status.ELIMINADA));
        when(persistencePort.findDeletion(1L)).thenReturn(Mono.empty());
        when(persistencePort.delete(eq(1L), anyString()))
                .thenReturn(Mono.just(new BootcampDeletion(1L, "key", List.of(5L), false)));
        when(capacityGateway.deleteCapacities("key", List.of(5L)))
                .thenReturn(Mono.just(new CapacityDeletionReply(CapacityDeletionReply.Outcome.COMPLETED, deleted)));
        when(persistencePort.completeDeletion(1L)).thenReturn(Mono.empty());

        StepVerifier.create(useCase.delete(1L))
                .expectNext(new BootcampDeletionResult(1L, false, deleted))
                .verifyComplete();
        verify(persistencePort).completeDeletion(1L);
    }

    @Test
    void deletesBootcampWithoutExclusiveCapacitiesWithoutCallingCapacityService() {
        when(persistencePort.findDeletion(1L)).thenReturn(Mono.empty());
        when(persistencePort.delete(eq(1L), anyString()))
                .thenReturn(Mono.just(new BootcampDeletion(1L, "key", List.of(), false)));

        StepVerifier.create(useCase.delete(1L))
                .expectNext(new BootcampDeletionResult(1L, false, List.of()))
                .verifyComplete();
        verifyNoInteractions(capacityGateway);
    }

    @Test
    void keepsDeletionPendingWhenCapacityServiceDoesNotFinish() {
        when(persistencePort.findDeletion(1L)).thenReturn(Mono.empty());
        when(persistencePort.delete(eq(1L), anyString()))
                .thenReturn(Mono.just(new BootcampDeletion(1L, "key", List.of(5L), false)));
        when(capacityGateway.deleteCapacities("key", List.of(5L)))
                .thenReturn(Mono.just(CapacityDeletionReply.pending(List.of(5L))));

        StepVerifier.create(useCase.delete(1L))
                .assertNext(result -> {
                    assertThat(result.pending()).isTrue();
                    assertThat(result.capacidades())
                            .containsExactly(new CapacityDeletion(5L, CapacityDeletion.Status.PENDIENTE));
                })
                .verifyComplete();
        verify(persistencePort, never()).completeDeletion(any());
    }

    @Test
    void retryResumesPendingDeletionWithSameKeyAndIds() {
        when(persistencePort.findDeletion(1L))
                .thenReturn(Mono.just(new BootcampDeletion(1L, "same-key", List.of(5L, 6L), false)));
        when(capacityGateway.deleteCapacities("same-key", List.of(5L, 6L)))
                .thenReturn(Mono.just(new CapacityDeletionReply(CapacityDeletionReply.Outcome.COMPLETED, List.of())));
        when(persistencePort.completeDeletion(1L)).thenReturn(Mono.empty());

        StepVerifier.create(useCase.delete(1L)).expectNextCount(1).verifyComplete();
        verify(persistencePort, never()).delete(any(), any());
    }

    @Test
    void concurrentRequestResumesPendingLeftByTheOtherRequest() {
        when(persistencePort.findDeletion(1L))
                .thenReturn(Mono.empty())
                .thenReturn(Mono.just(new BootcampDeletion(1L, "other-key", List.of(5L), false)));
        when(persistencePort.delete(eq(1L), anyString())).thenReturn(Mono.empty());
        when(capacityGateway.deleteCapacities("other-key", List.of(5L)))
                .thenReturn(Mono.just(CapacityDeletionReply.pending(List.of(5L))));

        StepVerifier.create(useCase.delete(1L))
                .assertNext(result -> assertThat(result.pending()).isTrue())
                .verifyComplete();
    }

    @Test
    void rejectsMissingBootcamp() {
        when(persistencePort.findDeletion(1L)).thenReturn(Mono.empty());
        when(persistencePort.delete(eq(1L), anyString())).thenReturn(Mono.empty());

        expectDeleteError(TechnicalMessage.BOOTCAMP_NOT_FOUND);
    }

    @Test
    void marksDeletionInReviewWhenCapacityServiceRejectsIt() {
        when(persistencePort.findDeletion(1L))
                .thenReturn(Mono.just(new BootcampDeletion(1L, "key", List.of(5L), false)));
        when(capacityGateway.deleteCapacities("key", List.of(5L)))
                .thenReturn(Mono.just(new CapacityDeletionReply(CapacityDeletionReply.Outcome.CONFLICT, List.of())));
        when(persistencePort.markDeletionInReview(1L)).thenReturn(Mono.empty());

        expectDeleteError(TechnicalMessage.BOOTCAMP_DELETION_IN_REVIEW);
        verify(persistencePort).markDeletionInReview(1L);
    }

    @Test
    void deletionInReviewIsNotRetriedAutomatically() {
        when(persistencePort.findDeletion(1L))
                .thenReturn(Mono.just(new BootcampDeletion(1L, "key", List.of(5L), true)));

        expectDeleteError(TechnicalMessage.BOOTCAMP_DELETION_IN_REVIEW);
        verifyNoInteractions(capacityGateway);
    }

    private void expectDeleteError(TechnicalMessage expectedMessage) {
        StepVerifier.create(useCase.delete(1L))
                .expectErrorSatisfies(error -> assertThat(error)
                        .isInstanceOfSatisfying(BusinessException.class,
                                business -> assertThat(business.getTechnicalMessage()).isEqualTo(expectedMessage)))
                .verify();
    }

    @Test
    void acceptsExtremeSchedulesWithinTheSameDay() {
        stubSuccessfulPersistence();
        Bootcamp bootcamp = new Bootcamp(null, "Bootcamp Java", "Formación intensiva",
                java.time.LocalDate.of(2027, 1, 15), 1, java.time.LocalTime.MIDNIGHT,
                java.time.LocalTime.of(23, 59), List.of(1L));

        StepVerifier.create(useCase.register(bootcamp))
                .assertNext(saved -> {
                    assertThat(saved.horaInicio()).isEqualTo(java.time.LocalTime.MIDNIGHT);
                    assertThat(saved.horaFin()).isEqualTo(java.time.LocalTime.of(23, 59));
                })
                .verifyComplete();
    }

    @Test
    void rejectsBootcampWhenSomeCapacityDoesNotExist() {
        when(persistencePort.existsByNombreIgnoreCase(anyString())).thenReturn(Mono.just(false));
        when(capacityGateway.findByIds(List.of(1L, 2L)))
                .thenReturn(Mono.just(List.of(new Capacity(1L, "Capacidad 1", List.of()))));

        expectBusinessError(bootcamp(List.of(1L, 2L)), TechnicalMessage.CAPACITY_NOT_FOUND);
        verify(persistencePort, never()).save(any());
        verifyNoInteractions(reportGateway);
    }

    @Test
    void doesNotSaveWhenCapacityServiceIsUnavailable() {
        when(persistencePort.existsByNombreIgnoreCase(anyString())).thenReturn(Mono.just(false));
        when(capacityGateway.findByIds(any()))
                .thenReturn(Mono.error(new BusinessException(TechnicalMessage.CAPACITY_SERVICE_UNAVAILABLE)));

        expectBusinessError(bootcamp(List.of(1L)), TechnicalMessage.CAPACITY_SERVICE_UNAVAILABLE);
        verify(persistencePort, never()).save(any());
    }

    @Test
    void assignsFullDayScheduleWhenNoTimesAreProvided() {
        stubSuccessfulPersistence();

        StepVerifier.create(useCase.register(withSchedule(null, null)))
                .assertNext(saved -> {
                    assertThat(saved.horaInicio()).isEqualTo(Bootcamp.HORA_INICIO_POR_DEFECTO);
                    assertThat(saved.horaFin()).isEqualTo(Bootcamp.HORA_FIN_POR_DEFECTO);
                })
                .verifyComplete();
    }

    @Test
    void rejectsMissingStartOrEndTime() {
        expectBusinessError(withSchedule(null, java.time.LocalTime.of(12, 0)), TechnicalMessage.BOOTCAMP_INVALID_SCHEDULE);
        expectBusinessError(withSchedule(java.time.LocalTime.of(8, 0), null), TechnicalMessage.BOOTCAMP_INVALID_SCHEDULE);
    }

    @Test
    void rejectsStartTimeEqualToOrAfterEndTime() {
        expectBusinessError(withSchedule(java.time.LocalTime.of(12, 0), java.time.LocalTime.of(12, 0)),
                TechnicalMessage.BOOTCAMP_INVALID_SCHEDULE);
        expectBusinessError(withSchedule(java.time.LocalTime.of(13, 0), java.time.LocalTime.of(12, 0)),
                TechnicalMessage.BOOTCAMP_INVALID_SCHEDULE);
        verifyNoInteractions(persistencePort);
    }

    @Test
    void calculatesEndDateIncludingBothBoundaryDays() {
        assertThat(bootcamp(List.of(1L)).fechaFin()).isEqualTo(java.time.LocalDate.of(2027, 2, 13));
        Bootcamp oneDay = new Bootcamp(null, "A", "A", java.time.LocalDate.of(2027, 1, 15), 1,
                java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L));
        assertThat(oneDay.fechaFin()).isEqualTo(oneDay.fechaLanzamiento());
    }

    @Test
    void notifiesReportOnceAfterSavingTheBootcamp() {
        stubSuccessfulPersistence();

        StepVerifier.create(useCase.register(bootcamp(List.of(1L, 2L))))
                .assertNext(saved -> verify(reportGateway).notifyBootcampRegistered(saved))
                .verifyComplete();
    }

    @Test
    void registrationSucceedsEvenIfReportGatewayFails() {
        stubSuccessfulPersistence();
        when(reportGateway.notifyBootcampRegistered(any())).thenReturn(Mono.error(new IllegalStateException("down")));

        StepVerifier.create(useCase.register(bootcamp(List.of(1L))))
                .assertNext(saved -> assertThat(saved.nombre()).isEqualTo("Bootcamp Java"))
                .verifyComplete();
    }

    @Test
    void doesNotNotifyReportWhenRegistrationIsRejected() {
        expectBusinessError(bootcamp(List.of()), TechnicalMessage.BOOTCAMP_INVALID_CAPACITY_COUNT);
        when(persistencePort.existsByNombreIgnoreCase("Bootcamp Java")).thenReturn(Mono.just(true));
        expectBusinessError(bootcamp(List.of(1L)), TechnicalMessage.BOOTCAMP_NAME_ALREADY_EXISTS);

        verifyNoInteractions(reportGateway);
    }

    @Test
    void findsBootcampById() {
        Bootcamp bootcamp = bootcamp(List.of(1L));
        when(persistencePort.findById(7L)).thenReturn(Mono.just(bootcamp));

        StepVerifier.create(useCase.findById(7L)).expectNext(bootcamp).verifyComplete();
    }

    @Test
    void failsWithNotFoundWhenBootcampDoesNotExist() {
        when(persistencePort.findById(7L)).thenReturn(Mono.empty());

        StepVerifier.create(useCase.findById(7L))
                .expectErrorSatisfies(error -> assertThat(((BusinessException) error).getTechnicalMessage())
                        .isEqualTo(TechnicalMessage.BOOTCAMP_NOT_FOUND))
                .verify();
    }

    private Bootcamp withSchedule(java.time.LocalTime start, java.time.LocalTime end) {
        return new Bootcamp(null, "Bootcamp Java", "Formación intensiva",
                java.time.LocalDate.of(2027, 1, 15), 30, start, end, List.of(1L));
    }

    private void expectBusinessError(Bootcamp bootcamp, TechnicalMessage expectedMessage) {
        StepVerifier.create(useCase.register(bootcamp))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(BusinessException.class);
                    assertThat(((BusinessException) error).getTechnicalMessage()).isEqualTo(expectedMessage);
                })
                .verify();
    }

    private Bootcamp bootcamp(List<Long> capacityIds) {
        return new Bootcamp(null, "Bootcamp Java", "Formación intensiva",
                java.time.LocalDate.of(2027, 1, 15), 30, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), capacityIds);
    }

    private void stubSuccessfulPersistence() {
        when(persistencePort.existsByNombreIgnoreCase(anyString())).thenReturn(Mono.just(false));
        when(persistencePort.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
        lenient().when(reportGateway.notifyBootcampRegistered(any())).thenReturn(Mono.empty());
        lenient().when(capacityGateway.findByIds(any())).thenAnswer(invocation ->
                Mono.just(invocation.<List<Long>>getArgument(0).stream()
                        .map(id -> new Capacity(id, "Capacidad " + id, List.of())).toList()));
    }
}
