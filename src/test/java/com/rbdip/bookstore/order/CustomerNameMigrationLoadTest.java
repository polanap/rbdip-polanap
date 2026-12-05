package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "spring.flyway.target=5")
class CustomerNameMigrationLoadTest {

    private static final List<String> CUSTOMER_NAMES = List.of("Анна де Врис", "Платон", "Анна  ");

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private TestRestTemplate rest;

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        var seedDataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(seedDataSource).target("2").load().migrate();
        var seedJdbc = new JdbcTemplate(seedDataSource);
        seedJdbc.update("INSERT INTO customers (full_name, address) VALUES (?, ?)", "Старый Клиент", "Адрес");
        Flyway.configure().dataSource(seedDataSource).target("4").load().migrate();
        seedJdbc.execute("""
                CREATE UNIQUE INDEX CONCURRENTLY customers_name_contact_uidx
                    ON customers (first_name, last_name, address, phone) NULLS NOT DISTINCT
                """);
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void createsAndListsOrdersWhileContractMigrationRuns() throws Exception {
        Long productId = jdbc.queryForObject(
                "INSERT INTO products (name, price) VALUES ('Book', 10) RETURNING id", Long.class);
        assertThat(jdbc.queryForMap("SELECT first_name, last_name FROM customers WHERE full_name = 'Старый Клиент'"))
                .containsEntry("first_name", "Старый")
                .containsEntry("last_name", "Клиент");
        jdbc.update("INSERT INTO customers (full_name) VALUES ('Старый Писатель')");
        assertThat(jdbc.queryForObject(
                "SELECT last_name FROM customers WHERE full_name = 'Старый Писатель'", String.class))
                .isEqualTo("Писатель");

        for (String name : CUSTOMER_NAMES) {
            exerciseApi(productId, name);
        }
        assertThat(jdbc.queryForList(
                "SELECT full_name FROM customers WHERE full_name IN (?, ?, ?)", String.class,
                CUSTOMER_NAMES.toArray()))
                .containsExactlyInAnyOrderElementsOf(CUSTOMER_NAMES);

        runContractUnderLoad(productId);

        for (String name : CUSTOMER_NAMES) {
            exerciseApi(productId, name);
        }
        exerciseApi(productId, "Новый Клиент");
        assertThat(jdbc.queryForList(
                "SELECT column_name FROM information_schema.columns WHERE table_name = 'customers'", String.class))
                .contains("first_name", "last_name")
                .doesNotContain("full_name");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM customers", Integer.class))
                .isEqualTo(2 + CUSTOMER_NAMES.size() + 1);
    }

    private void runContractUnderLoad(Long productId) throws Exception {
        ExecutorService workers = Executors.newFixedThreadPool(CUSTOMER_NAMES.size());
        CountDownLatch started = new CountDownLatch(CUSTOMER_NAMES.size());
        AtomicBoolean running = new AtomicBoolean(true);
        List<Future<?>> requests = new ArrayList<>();
        try {
            for (String name : CUSTOMER_NAMES) {
                requests.add(workers.submit(() -> {
                    exerciseApi(productId, name);
                    started.countDown();
                    while (running.get()) {
                        exerciseApi(productId, name);
                    }
                }));
            }
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();
            Flyway.configure().dataSource(dataSource).load().migrate();
        } finally {
            running.set(false);
            workers.shutdown();
            if (!workers.awaitTermination(15, TimeUnit.SECONDS)) {
                workers.shutdownNow();
                throw new AssertionError("HTTP workers did not finish");
            }
        }
        for (Future<?> request : requests) {
            request.get();
        }
    }

    private void exerciseApi(Long productId, String name) {
        var request = new CreateOrderRequest(name, "Адрес", null, "regular", null,
                List.of(new CreateOrderRequest.Item(productId, 1)));
        assertThat(rest.postForEntity("/orders", request, Void.class).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        ResponseEntity<List> orders = rest.getForEntity("/orders", List.class);
        assertThat(orders.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(orders.getBody()).anySatisfy(order -> {
            assertThat(order).isInstanceOf(Map.class);
            assertThat(((Map<?, ?>) order).get("customerFullName")).isEqualTo(name);
        });
    }
}
