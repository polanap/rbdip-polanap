package com.rbdip.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {

    @Query(value = """
            SELECT EXISTS (
                SELECT 1
                FROM order_items i
                JOIN orders o ON o.id = i.order_id
                JOIN customers c ON c.id = o.customer_id
                CROSS JOIN customer_name_parts(:customerName) AS parts
                WHERE i.product_id = :productId
                    AND c.first_name = parts[1] AND c.last_name = parts[2]
            )
            """, nativeQuery = true)
    boolean existsPurchase(Long productId, String customerName);
}
