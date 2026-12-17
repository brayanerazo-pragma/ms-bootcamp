package com.example.resilient_api.infrastructure.adapters.persistenceadapter;

import com.example.resilient_api.domain.model.Bootcamp;
import com.example.resilient_api.domain.model.BootcampListQuery;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.IntStream;

import static com.example.resilient_api.domain.model.BootcampListQuery.Direction.ASC;
import static com.example.resilient_api.domain.model.BootcampListQuery.Direction.DESC;
import static com.example.resilient_api.domain.model.BootcampListQuery.SortBy.CANTIDAD_CAPACIDADES;
import static com.example.resilient_api.domain.model.BootcampListQuery.SortBy.NOMBRE;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfEnvironmentVariable(named = "BOOTCAMP_MYSQL_TEST", matches = "true")
class BootcampPersistenceIntegrationTest {
    @Autowired
    private BootcampPersistenceAdapter adapter;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.r2dbc.url", () -> System.getenv("BOOTCAMP_TEST_R2DBC_URL"));
        registry.add("spring.r2dbc.username", () -> System.getenv("BOOTCAMP_TEST_DB_USERNAME"));
        registry.add("spring.r2dbc.password", () -> System.getenv("BOOTCAMP_TEST_DB_PASSWORD"));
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
    }

    private void assertNames(BootcampListQuery query, String... names) {
        StepVerifier.create(adapter.findPage(query)).assertNext(page -> {
            assertThat(page.totalElements()).isEqualTo(4);
            assertThat(page.content()).extracting(Bootcamp::nombre).containsExactly(names);
            page.content().forEach(item -> assertThat(item.capacidadIds()).isNotEmpty());
        }).verifyComplete();
    }
}
