package com.rbdip.bookstore.order;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO customers (first_name, last_name, address, phone)
            SELECT parts[1], parts[2], :address, :phone
            FROM customer_name_parts(:fullName) AS parts
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    void insertIfAbsent(String fullName, String address, String phone);

    @Query(value = """
            SELECT c.id, c.first_name, c.last_name, c.address, c.phone
            FROM customers c CROSS JOIN customer_name_parts(:fullName) AS parts
            WHERE c.first_name = parts[1] AND c.last_name = parts[2]
                AND c.address IS NOT DISTINCT FROM :address
                AND c.phone IS NOT DISTINCT FROM :phone
            """, nativeQuery = true)
    Customer findByNameAndContact(String fullName, String address, String phone);
}
