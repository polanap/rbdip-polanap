package com.rbdip.bookstore.order;

import com.rbdip.bookstore.review.PurchaseHistory;
import org.springframework.stereotype.Service;

@Service
class OrderPurchaseHistory implements PurchaseHistory {

    private final OrderItemRepository orderItems;

    OrderPurchaseHistory(OrderItemRepository orderItems) {
        this.orderItems = orderItems;
    }

    @Override
    public boolean hasPurchase(Long productId, String customerName) {
        return orderItems.existsPurchase(productId, customerName);
    }
}
