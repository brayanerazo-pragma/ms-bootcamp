package com.example.resilient_api.infrastructure.adapters.persistenceadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampDeletion;
import com.example.resilient_api.domain.model.BootcampListQuery;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.time.LocalDate;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
    private WebTestClient webClient;

    private static HttpServer capacityServer;
    private static final AtomicReference<String> REQUEST_BODY = new AtomicReference<>();
    private static final AtomicReference<String> DELETION_BODY = new AtomicReference<>();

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
            DELETION_BODY.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] body = "{\"operationId\":\"op\",\"pending\":false,\"results\":[]}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        capacityServer.start();
        registry.add("capacity-service.base-url", () -> "http://127.0.0.1:" + capacityServer.getAddress().getPort());
    }

    @AfterAll
    static void stopServer() {
        if (capacityServer != null) {
            capacityServer.stop(0);
        }
    }

    @Test
    void sortsBothDirectionsWithStableTiesAndPagesInMysql() {
        var records = List.of(
                new Bootcamp(null, "Delta", "D", LocalDate.of(2028, 1, 1), 1, List.of(1L, 2L)),
                new Bootcamp(null, "Alpha", "A", LocalDate.of(2028, 1, 1), 1, List.of(3L)),
                new Bootcamp(null, "Bravo", "B", LocalDate.of(2028, 1, 1), 1, List.of(4L, 5L)),
                new Bootcamp(null, "Charlie", "C", LocalDate.of(2028, 1, 1), 1, List.of(6L, 7L, 8L)));
        StepVerifier.create(Flux.fromIterable(records).concatMap(adapter::save).count())
                .expectNext(4L).verifyComplete();

        assertNames(new BootcampListQuery(0, 10, NOMBRE, ASC), "Alpha", "Bravo", "Charlie", "Delta");
        assertNames(new BootcampListQuery(0, 10, NOMBRE, DESC), "Delta", "Charlie", "Bravo", "Alpha");
        assertNames(new BootcampListQuery(0, 10, CANTIDAD_CAPACIDADES, ASC), "Alpha", "Delta", "Bravo", "Charlie");
        assertNames(new BootcampListQuery(0, 10, CANTIDAD_CAPACIDADES, DESC), "Charlie", "Delta", "Bravo", "Alpha");
        assertNames(new BootcampListQuery(1, 2, NOMBRE, ASC), "Charlie", "Delta");
        assertNames(new BootcampListQuery(3, 2, NOMBRE, ASC));
        assertNames(new BootcampListQuery(0, 100, NOMBRE, ASC), "Alpha", "Bravo", "Charlie", "Delta");

        var extra = IntStream.rangeClosed(1, 101).mapToObj(index -> new Bootcamp(
                null, "Extra " + index, "Extra", LocalDate.of(2028, 1, 1), 1, List.of(1L))).toList();
        StepVerifier.create(Flux.fromIterable(extra).concatMap(adapter::save).count())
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
                .jsonPath("$.content[0].capacidades[0].nombre").isEqualTo("Backend")
                .jsonPath("$.content[0].capacidades[0].tecnologias[0].nombre").isEqualTo("Java");
        assertThat(REQUEST_BODY.get()).isEqualTo("{\"ids\":[3]}");
    }

    @Test
    void deletesOnlyExclusiveCapacitiesAndKeepsPendingStateInMysql() {
        Long first = adapter.save(new Bootcamp(null, "Eliminar A", "A", LocalDate.of(2028, 1, 1), 1,
                List.of(901L, 902L))).block().id();
        Long second = adapter.save(new Bootcamp(null, "Eliminar B", "B", LocalDate.of(2028, 1, 1), 1,
                List.of(902L))).block().id();
        Long third = adapter.save(new Bootcamp(null, "Eliminar C", "C", LocalDate.of(2028, 1, 1), 1,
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

    private void assertNames(BootcampListQuery query, String... names) {
        StepVerifier.create(adapter.findPage(query)).assertNext(page -> {
            assertThat(page.totalElements()).isEqualTo(4);
            assertThat(page.content()).extracting(Bootcamp::nombre).containsExactly(names);
            page.content().forEach(item -> assertThat(item.capacidadIds()).isNotEmpty());
        }).verifyComplete();
    }
}
