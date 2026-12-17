package com.example.resilient_api.domain.usecase;

import com.example.resilient_api.domain.enums.TechnicalMessage;
import com.example.resilient_api.domain.exceptions.BusinessException;
import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.spi.BootcampPersistencePort;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BootcampUseCaseTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-16T00:00:00Z"),
            ZoneOffset.UTC);

    @Mock
    private BootcampPersistencePort persistencePort;

    private BootcampUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new BootcampUseCase(persistencePort, CLOCK);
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
                java.time.LocalDate.of(2026, 12, 16), 30, List.of(1L));

        expectBusinessError(bootcamp, TechnicalMessage.BOOTCAMP_INVALID_LAUNCH_DATE);
    }

    @Test
    void rejectsInvalidDuration() {
        Bootcamp bootcamp = new Bootcamp(null, "Bootcamp Java", "Formación intensiva",
                java.time.LocalDate.of(2027, 1, 15), 0, List.of(1L));

        expectBusinessError(bootcamp, TechnicalMessage.BOOTCAMP_INVALID_DURATION);
    }

    @Test
    void trimsNamesAndDescriptionsBeforeCheckingUniquenessAndSaving() {
        stubSuccessfulPersistence();
        Bootcamp bootcamp = new Bootcamp(null, "  Bootcamp Java  ", "  Formación intensiva  ",
                java.time.LocalDate.of(2027, 1, 15), 30, List.of(1L));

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
                java.time.LocalDate.of(2027, 1, 15), 30, List.of(1L));

        expectBusinessError(bootcamp, TechnicalMessage.BOOTCAMP_INVALID_NAME);
    }

    @Test
    void rejectsDescriptionsLongerThanOneHundredCharacters() {
        Bootcamp bootcamp = new Bootcamp(null, "Bootcamp Java", "d".repeat(101),
                java.time.LocalDate.of(2027, 1, 15), 30, List.of(1L));

        expectBusinessError(bootcamp, TechnicalMessage.BOOTCAMP_INVALID_DESCRIPTION);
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
                java.time.LocalDate.of(2027, 1, 15), 30, capacityIds);
    }

    private void stubSuccessfulPersistence() {
        when(persistencePort.existsByNombreIgnoreCase(anyString())).thenReturn(Mono.just(false));
        when(persistencePort.save(any())).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));
    }
}
