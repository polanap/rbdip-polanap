package com.rbdip.bookstore.review;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ReviewService {

    private static final Logger LOG = LoggerFactory.getLogger(ReviewService.class);

    private final ReviewRepository reviewRepository;
    private final PurchaseHistory purchaseHistory;

    public ReviewService(ReviewRepository reviewRepository, PurchaseHistory purchaseHistory) {
        this.reviewRepository = reviewRepository;
        this.purchaseHistory = purchaseHistory;
    }

    public Review addReview(Long productId, String authorName, Integer rating, String comment) {
        boolean hasMatchingPurchase = authorName != null && purchaseHistory.hasPurchase(productId, authorName);
        Review review = new Review(productId, authorName == null ? "anonymous" : authorName, rating, comment);
        Review saved = reviewRepository.save(review);
        LOG.debug("Review {} has a matching purchase: {}", saved.getId(), hasMatchingPurchase);
        return saved;
    }

    public List<Review> listReviews(Long productId) {
        return reviewRepository.findByProductId(productId);
    }
}
