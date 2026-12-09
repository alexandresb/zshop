package com.zshop.orderplacement.domain;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

public class OrderTests {

    @Test
    void repeatingRejectedOrderWithSameReasonIsIdempotent() {
        Order order = newOrder();
        order.reject("CARD_DECLINED");
       // l'order est désormais en état rejected lors de la deuxième invocation '
        order.reject("CARD_DECLINED");

        assertEquals(OrderStatus.REJECTED, order.getStatus());
        assertEquals("CARD_DECLINED", order.getRejectionReason());
    }

    @Test
    void repeatingRejectedOrderWithDifferentReasonThrowsException() {
        Order order = newOrder();
        order.reject("CARD_DECLINED");
        //on vérifie que l'appel de reject avec une raison différente lève une exception
        assertThrows(IllegalStateException.class,
                () -> order.reject("INSUFFICIENT_STOCK"));
        assertEquals(OrderStatus.REJECTED, order.getStatus());
        assertEquals("CARD_DECLINED", order.getRejectionReason());
    }

    @Test
    void rejectRequiresNonBlankReason() {
        Order order = newOrder();

        assertThrows(IllegalArgumentException.class, () -> order.reject(null));
        assertThrows(IllegalArgumentException.class, () -> order.reject("  "));
        assertEquals(OrderStatus.PENDING, order.getStatus());
    }

    private Order newOrder() {
        return Order.create(UUID.randomUUID(), "cust-1", new BigDecimal("100.00"));
    }
}
