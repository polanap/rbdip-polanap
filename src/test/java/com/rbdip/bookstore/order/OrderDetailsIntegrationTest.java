package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.reference.AbstractIntegrationTest;
import com.rbdip.bookstore.review.PurchaseHistory;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Map;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;

class OrderDetailsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @Autowired
    private PurchaseHistory purchaseHistory;

    @Test
    void listsAllOrdersAndTheirItemsWithOneQuery() {
        Long firstBook = createProduct("First book");
        Long secondBook = createProduct("Second book");
        createOrder("Анна де Врис",
                new CreateOrderRequest.Item(firstBook, 1), new CreateOrderRequest.Item(secondBook, 2));
        createOrder("Иван Петров", new CreateOrderRequest.Item(secondBook, 3));
        jdbcTemplate.update("""
                INSERT INTO orders (customer_id)
                SELECT id FROM customers WHERE first_name = 'Анна'
                """);

        var statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        var response = restTemplate.exchange("/orders", HttpMethod.GET, null,
                new ParameterizedTypeReference<List<Map<String, Object>>>() { });

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).extracting(order -> order.get("items"))
                .containsExactlyInAnyOrder(
                        List.of(Map.of("productName", "Second book", "quantity", 3)),
                        List.of(),
                        List.of(Map.of("productName", "First book", "quantity", 1),
                                Map.of("productName", "Second book", "quantity", 2)));
        assertThat(response.getBody()).extracting(order -> order.get("customerFullName"))
                .containsExactlyInAnyOrder("Анна де Врис", "Анна де Врис", "Иван Петров");
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    @Test
    void matchesPurchasesByProductAndNameAndAcceptsReviewsWithoutAMatch() {
        Long purchased = createProduct("Purchased book");
        Long other = createProduct("Other book");
        createOrder("Анна де Врис", new CreateOrderRequest.Item(purchased, 1));

        assertThat(purchaseHistory.hasPurchase(purchased, "Анна де Врис")).isTrue();
        assertThat(purchaseHistory.hasPurchase(purchased, "Другой Читатель")).isFalse();
        assertThat(purchaseHistory.hasPurchase(other, "Анна де Врис")).isFalse();

        var response = restTemplate.postForEntity("/products/{id}/reviews",
                Map.of("authorName", "Анна де Врис", "rating", 5), Void.class, other);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    }

    private Long createProduct(String name) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO products (name, price) VALUES (?, 10) RETURNING id", Long.class, name);
    }

    private void createOrder(String name, CreateOrderRequest.Item... items) {
        var request = new CreateOrderRequest(name, "Адрес", null, "regular", null, List.of(items));
        assertThat(restTemplate.postForEntity("/orders", request, Void.class).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);
    }
}
