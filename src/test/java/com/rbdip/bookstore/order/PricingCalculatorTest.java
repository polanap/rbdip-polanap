package com.rbdip.bookstore.order;

import static org.assertj.core.api.Assertions.assertThat;

import com.rbdip.bookstore.order.PricingCalculator.LineItem;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PricingCalculatorTest {

    private final PricingCalculator calculator = new PricingCalculator();

    @ParameterizedTest
    @CsvSource({
        "10, 100.00",
        "11, 104.50"
    })
    void appliesBulkDiscountOnlyAboveTenUnits(int quantity, String expected) {
        assertTotal(List.of(line("10.00", quantity)), "regular", null, expected);
    }

    @ParameterizedTest
    @CsvSource({
        "999.99, 999.99",
        "1000.00, 1000.00",
        "1000.01, 980.01"
    })
    void appliesLargeOrderDiscountOnlyAboveOneThousand(String price, String expected) {
        assertTotal(List.of(line(price, 1)), "regular", null, expected);
    }

    @ParameterizedTest
    @CsvSource({
        "vip, SAVE10, 80.00",
        "wholesale, SAVE20PERCENT, 68.00",
        "regular, unknown, 100.00",
        "unknown, , 100.00",
        ", , 100.00"
    })
    void combinesCustomerDiscountAndCoupon(String customerType, String couponCode, String expected) {
        assertTotal(List.of(line("100.00", 1)), customerType, couponCode, expected);
    }

    @Test
    void checksLargeOrderThresholdAfterCustomerDiscountAndCoupon() {
        assertTotal(List.of(line("1200.00", 1)), "vip", "SAVE20PERCENT", "864.00");
    }

    @Test
    void appliesAllDiscountsInOrderAcrossMultipleLines() {
        assertTotal(List.of(line("110.00", 11), line("80.00", 1)), "vip", "SAVE10", "1074.62");
    }

    @Test
    void skipsLargeOrderDiscountWhenCouponBringsTotalExactlyToThreshold() {
        assertTotal(List.of(line("1010.00", 1)), "regular", "SAVE10", "1000.00");
    }

    @ParameterizedTest
    @CsvSource({
        "9.99, 1, SAVE10",
        "10.00, 1, SAVE10",
        "-10.00, 1,",
        "10.00, -1,",
        "10.00, 0,"
    })
    void returnsZeroForNonPositiveTotal(String price, int quantity, String couponCode) {
        assertTotal(List.of(line(price, quantity)), "regular", couponCode, "0.00");
    }

    @Test
    void returnsZeroForEmptyOrder() {
        assertTotal(List.of(), "regular", null, "0.00");
    }

    @Test
    void sumsUnroundedLinesBeforeRoundingHalfUp() {
        assertTotal(List.of(line("0.002", 1), line("0.003", 1)), "regular", null, "0.01");
    }

    private static LineItem line(String price, int quantity) {
        return new LineItem(new BigDecimal(price), quantity);
    }

    private void assertTotal(List<LineItem> items, String customerType, String couponCode, String expected) {
        BigDecimal total = calculator.calculateOrderTotal(items, customerType, couponCode);
        assertThat(total).isEqualTo(new BigDecimal(expected));
    }
}
