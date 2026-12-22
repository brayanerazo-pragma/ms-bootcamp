package com.example.resilient_api.infrastructure.adapters.persistenceadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDeletion;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.example.resilient_api.domain.model.BootcampReport;
import com.example.resilient_api.domain.model.Capacity;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.LocalDate;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;

import static com.example.resilient_api.domain.model.BootcampListQuery.Direction.ASC;
import static com.example.resilient_api.domain.model.BootcampListQuery.Direction.DESC;
import static com.example.resilient_api.domain.model.BootcampListQuery.SortBy.CANTIDAD_CAPACIDADES;
import static com.example.resilient_api.domain.model.BootcampListQuery.SortBy.NOMBRE;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named = "BOOTCAMP_MYSQL_TEST", matches = "true")
class BootcampPersistenceIntegrationTest {
    @Autowired
    private BootcampPersistenceAdapter adapter;

    @Autowired
    private ReportOutboxAdapter outbox;

    @Autowired
    private WebTestClient webClient;

    @Autowired
    private DatabaseClient databaseClient;

    private static HttpServer capacityServer;
    private static final AtomicReference<String> REQUEST_BODY = new AtomicReference<>();
    private static final AtomicReference<String> DELETION_BODY = new AtomicReference<>();
    private static final AtomicInteger RETRY_ATTEMPTS = new AtomicInteger();
    private static final List<String> RETRY_KEYS = new CopyOnWriteArrayList<>();

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) throws IOException {
        registry.add("spring.r2dbc.url", () -> System.getenv("BOOTCAMP_TEST_R2DBC_URL"));
        registry.add("spring.r2dbc.username", () -> System.getenv("BOOTCAMP_TEST_DB_USERNAME"));
        registry.add("spring.r2dbc.password", () -> System.getenv("BOOTCAMP_TEST_DB_PASSWORD"));
        capacityServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        capacityServer.createContext("/capacidades/por-ids", exchange -> {
            REQUEST_BODY.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            boolean authorized = "POST".equals(exchange.getRequestMethod())
                    && "ADMIN".equals(exchange.getRequestHeaders().getFirst("X-Role"));
            byte[] body = (authorized
                    ? "[{\"id\":3,\"nombre\":\"Backend\",\"tecnologias\":[{\"id\":9,\"nombre\":\"Java\"}]}]"
                    : "[]").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(authorized ? 200 : 403, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        capacityServer.createContext("/capacidades/eliminaciones", exchange -> {
            String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            DELETION_BODY.set(request);
            String key = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            var ids = new ObjectMapper().readTree(request).path("ids");
            boolean retryScenario = ids.size() == 1 && ids.get(0).asLong() == 904L;
            if (retryScenario) {
                RETRY_KEYS.add(key);
            }
            int status = retryScenario && RETRY_ATTEMPTS.incrementAndGet() <= 3 ? 503 : 200;
            String results = java.util.stream.StreamSupport.stream(ids.spliterator(), false)
                    .map(id -> "{\"id\":" + id.asLong() + ",\"status\":\"ELIMINADA\"}")
                    .collect(java.util.stream.Collectors.joining(","));
            byte[] body = ("{\"operationId\":\"" + key + "\",\"pending\":false,\"results\":["
                    + results + "]}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        capacityServer.start();
        registry.add("report-service.delivery.enabled", () -> "false");
        registry.add("capacity-service.base-url", () -> "http://127.0.0.1:" + capacityServer.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        if (capacityServer != null) {
            capacityServer.stop(0);
        }
    }

    @Test
    void storesTheReportWithTheBootcampUntilItIsDelivered() {
        List<Capacity> capacities = List.of(new Capacity(970L, "Backend",
                List.of(new Capacity.Technology(9L, "Java"))));
        Bootcamp saved = adapter.save(new Bootcamp(null, "Outbox HU008 " + System.nanoTime(), "Outbox",
                LocalDate.of(2028, 3, 1), 10, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0),
                List.of(970L)), capacities).block();

        StepVerifier.create(outbox.findDue(1000).filter(r -> r.bootcamp().id().equals(saved.id())))
                .expectNext(new BootcampReport(saved, capacities))
                .verifyComplete();

        outbox.markFailed(saved.id()).block();
        StepVerifier.create(outbox.findDue(1000).filter(r -> r.bootcamp().id().equals(saved.id())))
                .verifyComplete();

        outbox.markDelivered(saved.id()).block();
        assertThat(pendingReports(saved.id())).isZero();
    }

    @Test
    void doesNotKeepTheBootcampWhenItsReportCannotBeStored() {
        String name = "Outbox rollback " + System.nanoTime();
        List<Capacity> tooBig = List.of(new Capacity(971L, "x".repeat(70_000), List.of()));

        StepVerifier.create(adapter.save(new Bootcamp(null, name, "Outbox", LocalDate.of(2028, 3, 1), 10,
                        java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(971L)), tooBig))
                .expectError()
                .verify();

        StepVerifier.create(adapter.existsByNombreIgnoreCase(name)).expectNext(false).verifyComplete();
    }

    private long pendingReports(Long bootcampId) {
        return databaseClient.sql("SELECT COUNT(*) AS total FROM reportes_pendientes WHERE bootcamp_id = :id")
                .bind("id", bootcampId)
                .map(row -> row.get("total", Long.class)).one().block();
    }

    private Mono<Bootcamp> save(Bootcamp bootcamp) {
        return adapter.save(bootcamp, List.of());
    }

    @Test
    void savesAndFindsBootcampByIdWithScheduleAndCapacities() {
        Bootcamp saved = save(new Bootcamp(null, "Horario HU4A", "Horario", LocalDate.of(2028, 3, 1), 10,
                java.time.LocalTime.of(0, 0), java.time.LocalTime.of(23, 59), List.of(950L, 951L))).block();

        StepVerifier.create(adapter.findById(saved.id()))
                .assertNext(found -> {
                    assertThat(found.nombre()).isEqualTo("Horario HU4A");
                    assertThat(found.horaInicio()).isEqualTo(java.time.LocalTime.of(0, 0));
                    assertThat(found.horaFin()).isEqualTo(java.time.LocalTime.of(23, 59));
                    assertThat(found.fechaFin()).isEqualTo(LocalDate.of(2028, 3, 10));
                    assertThat(found.capacidadIds()).containsExactly(950L, 951L);
                })
                .verifyComplete();
        StepVerifier.create(adapter.findById(Long.MAX_VALUE)).verifyComplete();

        // Limpia el registro para no alterar las pruebas que cuentan filas.
        adapter.delete(saved.id(), UUID.randomUUID().toString()).block();
        adapter.completeDeletion(saved.id()).block();
    }

    @Test
    void sortsBothDirectionsWithStableTiesAndPagesInMysql() {
        var records = List.of(
                new Bootcamp(null, "Delta", "D", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L, 2L)),
                new Bootcamp(null, "Alpha", "A", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(3L)),
                new Bootcamp(null, "Bravo", "B", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(4L, 5L)),
                new Bootcamp(null, "Charlie", "C", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(6L, 7L, 8L)));
        StepVerifier.create(Flux.fromIterable(records).concatMap(this::save).count())
                .expectNext(4L).verifyComplete();

        assertNames(new BootcampListQuery(0, 10, NOMBRE, ASC), "Alpha", "Bravo", "Charlie", "Delta");
        assertNames(new BootcampListQuery(0, 10, NOMBRE, DESC), "Delta", "Charlie", "Bravo", "Alpha");
        assertNames(new BootcampListQuery(0, 10, CANTIDAD_CAPACIDADES, ASC), "Alpha", "Delta", "Bravo", "Charlie");
        assertNames(new BootcampListQuery(0, 10, CANTIDAD_CAPACIDADES, DESC), "Charlie", "Delta", "Bravo", "Alpha");
        assertNames(new BootcampListQuery(1, 2, NOMBRE, ASC), "Charlie", "Delta");
        assertNames(new BootcampListQuery(3, 2, NOMBRE, ASC));
        assertNames(new BootcampListQuery(0, 100, NOMBRE, ASC), "Alpha", "Bravo", "Charlie", "Delta");

        var extra = IntStream.rangeClosed(1, 101).mapToObj(index -> new Bootcamp(
                null, "Extra " + index, "Extra", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(1L))).toList();
        StepVerifier.create(Flux.fromIterable(extra).concatMap(this::save).count())
                .expectNext(101L).verifyComplete();
        StepVerifier.create(adapter.findPage(new BootcampListQuery(0, 100, NOMBRE, ASC)))
                .assertNext(page -> {
                    assertThat(page.totalElements()).isEqualTo(105);
                    assertThat(page.content()).hasSize(100);
                    assertThat(page.content()).allSatisfy(item -> assertThat(item.capacidadIds()).isNotEmpty());
                }).verifyComplete();
        StepVerifier.create(adapter.findPage(new BootcampListQuery(1, 100, NOMBRE, ASC)))
                .assertNext(page -> assertThat(page.content()).hasSize(5)).verifyComplete();

        webClient.get().uri("/bootcamps?size=1").header("X-Role", "ADMIN")
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.totalElements").isEqualTo(105)
                .jsonPath("$.content[0].nombre").isEqualTo("Alpha")
                .jsonPath("$.content[0].fechaFin").isEqualTo("2028-01-01")
                .jsonPath("$.content[0].horaInicio").isEqualTo("08:00")
                .jsonPath("$.content[0].horaFin").isEqualTo("12:00")
                .jsonPath("$.content[0].capacidades[0].nombre").isEqualTo("Backend")
                .jsonPath("$.content[0].capacidades[0].tecnologias[0].nombre").isEqualTo("Java");
        assertThat(REQUEST_BODY.get()).isEqualTo("{\"ids\":[3]}");
    }

    @Test
    void deletesOnlyExclusiveCapacitiesAndKeepsPendingStateInMysql() {
        Long first = save(new Bootcamp(null, "Eliminar A", "A", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0),
                List.of(901L, 902L))).block().id();
        Long second = save(new Bootcamp(null, "Eliminar B", "B", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0),
                List.of(902L))).block().id();
        Long third = save(new Bootcamp(null, "Eliminar C", "C", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0),
                List.of(903L))).block().id();

        webClient.delete().uri("/bootcamps/" + first).header("X-Role", "ADMIN")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.pending").isEqualTo(false);
        assertThat(DELETION_BODY.get()).isEqualTo("{\"ids\":[901]}");
        webClient.delete().uri("/bootcamps/" + first).header("X-Role", "ADMIN")
                .exchange().expectStatus().isNotFound();
        webClient.delete().uri("/bootcamps/" + second).header("X-Role", "ADMIN")
                .exchange().expectStatus().isOk();
        assertThat(DELETION_BODY.get()).isEqualTo("{\"ids\":[902]}");

        StepVerifier.create(adapter.delete(third, "00000000-0000-0000-0000-000000000903"))
                .expectNext(new BootcampDeletion(third, "00000000-0000-0000-0000-000000000903", List.of(903L), false))
                .verifyComplete();
        StepVerifier.create(adapter.markDeletionInReview(third).then(adapter.findDeletion(third)))
                .assertNext(deletion -> assertThat(deletion.inReview()).isTrue())
                .verifyComplete();
        StepVerifier.create(adapter.completeDeletion(third).then(adapter.findDeletion(third)))
                .verifyComplete();
    }

    @Test
    void retriesPendingDeletionWithSameKeyAfterDownstreamFailure() {
        RETRY_ATTEMPTS.set(0);
        RETRY_KEYS.clear();
        Long id = save(new Bootcamp(null, "Retry HU006", "Retry", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0),
                List.of(904L))).block().id();

        webClient.delete().uri("/bootcamps/" + id).header("X-Role", "ADMIN")
                .exchange().expectStatus().isAccepted().expectBody()
                .jsonPath("$.pending").isEqualTo(true)
                .jsonPath("$.capacidades[0].status").isEqualTo("PENDIENTE");
        StepVerifier.create(adapter.findDeletion(id))
                .assertNext(deletion -> assertThat(deletion.capacidadIds()).containsExactly(904L))
                .verifyComplete();

        webClient.delete().uri("/bootcamps/" + id).header("X-Role", "ADMIN")
                .exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.pending").isEqualTo(false)
                .jsonPath("$.capacidades[0].status").isEqualTo("ELIMINADA");
        assertThat(RETRY_KEYS).hasSize(4).doesNotContainNull().allMatch(RETRY_KEYS.get(0)::equals);
        StepVerifier.create(adapter.findDeletion(id)).verifyComplete();
    }

    @Test
    void rollsBackBootcampDeletionIfPendingRecordCannotBeStored() {
        String key = UUID.randomUUID().toString();
        Long first = save(new Bootcamp(null, "Rollback A", "A", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0),
                List.of(905L))).block().id();
        Long second = save(new Bootcamp(null, "Rollback B", "B", LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0),
                List.of(906L))).block().id();

        StepVerifier.create(adapter.delete(first, key)).expectNextCount(1).verifyComplete();
        StepVerifier.create(adapter.delete(second, key)).expectError().verify();
        StepVerifier.create(databaseClient.sql("SELECT COUNT(*) AS total FROM bootcamp_capacidades WHERE bootcamp_id = :id")
                        .bind("id", second).map((row, metadata) -> row.get("total", Long.class)).one())
                .expectNext(1L).verifyComplete();
        StepVerifier.create(adapter.delete(second, UUID.randomUUID().toString()))
                .expectNextCount(1).verifyComplete();
        StepVerifier.create(Mono.when(adapter.completeDeletion(first), adapter.completeDeletion(second)))
                .verifyComplete();
    }

    @Test
    void concurrentlyDeletingBootcampsPreservesExactlyOneExclusiveDeletion() {
        for (int attempt = 0; attempt < 10; attempt++) {
            long capacityId = 10000L + attempt;
            Long first = save(new Bootcamp(null, "Concurrent A " + attempt, "A",
                    LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(capacityId))).block().id();
            Long second = save(new Bootcamp(null, "Concurrent B " + attempt, "B",
                    LocalDate.of(2028, 1, 1), 1, java.time.LocalTime.of(8, 0), java.time.LocalTime.of(12, 0), List.of(capacityId))).block().id();
            StepVerifier.create(Mono.zip(adapter.delete(first, UUID.randomUUID().toString()),
                            adapter.delete(second, UUID.randomUUID().toString())))
                    .assertNext(pair -> assertThat(List.of(pair.getT1(), pair.getT2()).stream()
                            .flatMap(deletion -> deletion.capacidadIds().stream()).toList())
                            .containsExactly(capacityId))
                    .verifyComplete();
            StepVerifier.create(Mono.when(adapter.completeDeletion(first), adapter.completeDeletion(second)))
                    .verifyComplete();
        }
    }

    private void assertNames(BootcampListQuery query, String... names) {
        StepVerifier.create(adapter.findPage(query)).assertNext(page -> {
            assertThat(page.totalElements()).isEqualTo(4);
            assertThat(page.content()).extracting(Bootcamp::nombre).containsExactly(names);
            page.content().forEach(item -> assertThat(item.capacidadIds()).isNotEmpty());
        }).verifyComplete();
    }
}
