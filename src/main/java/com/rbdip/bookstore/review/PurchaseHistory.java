package com.rbdip.bookstore.review;

public interface PurchaseHistory {

    boolean hasPurchase(Long productId, String customerName);
}
