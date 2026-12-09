package com.zshop.paymentprocessing.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

public class PaymentTests {
    private Payment newPendingPayment() {
        return Payment.createPending(
                UUID.randomUUID(),
                new BigDecimal("39.90"),
                "SIM-TEST",
                "http://localhost:11001/mock-psp/SIM-TEST"
        );
    }

        @Test
        void decliningPendingPaymentChangesStatusAndStoresReason() {
            Payment payment = newPendingPayment(); // création d'un nouveau paiement en état PENDING

            boolean changed = payment.decline("CARD_DECLINED");

            assertTrue(changed); //on vérifie que decline() a retourné true
            //vérification du statut du paiement qui doit être DECLINED
            assertEquals(PaymentStatus.DECLINED, payment.getStatus());
            //vérification que la raison est bien celle passé en argument de decline()
            assertEquals("CARD_DECLINED", payment.getFailureReason());
        }

    @Test
    void repeatingDeclineIsIdempotent() {
        Payment payment = newPendingPayment();

        //invocation de 2 rejets consécutifs
        payment.decline("CARD_DECLINED");
        boolean changed = payment.decline("CARD_DECLINED");

        assertFalse(changed); // la deuxième invocation doit retournée FALSE
        assertEquals(PaymentStatus.DECLINED, payment.getStatus());
        assertEquals("CARD_DECLINED", payment.getFailureReason());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   "})
    void decliningWithoutValidReasonIsRejected(String reason) {
        Payment payment = newPendingPayment();
       //exception levée si la raison de refus de paiement n'est pas renseignée.
        assertThrows(
                IllegalArgumentException.class,
                () -> payment.decline(reason)
        );

        // L'invariant est préservé après l'exception : le statut est PENDING (initial) et la raison null.
        assertEquals(PaymentStatus.PENDING, payment.getStatus());
        assertNull(payment.getFailureReason());
    }

}
