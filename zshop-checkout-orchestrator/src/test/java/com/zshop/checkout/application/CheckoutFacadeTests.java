package com.zshop.checkout.application;

import com.zshop.checkout.messaging.saga.CheckoutSaga;
import com.zshop.checkout.messaging.saga.CheckoutSagaData;
import io.eventuate.tram.sagas.orchestration.SagaInstanceFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

//permet d'initialiser des mocks avec @Mock et de les injecter le tout sans avoir besoin d'un contexte Spring
@ExtendWith(MockitoExtension.class)
public class CheckoutFacadeTests {

    @Mock
    private CheckoutSaga checkoutSaga;

    @Mock
    private SagaInstanceFactory sagaInstanceFactory;

    //injection des mocks masquant les composants ETS dans une instance réelle de CheckoutFacade
    @InjectMocks
    private CheckoutFacade checkoutFacade;

    @Test
    void startCheckoutCreatesSagaWithExpectedData() {
        StartCheckoutDTO startCheckoutDTO = new StartCheckoutDTO(
                "cust-001",
                2L,
                2,
                new BigDecimal("44.00"));

        UUID checkoutId = checkoutFacade.startCheckout(startCheckoutDTO);

        //capture des données Saga transmises à ETS au sein de la méthode startCheckout()
        ArgumentCaptor<CheckoutSagaData> captor = ArgumentCaptor.forClass(CheckoutSagaData.class);

        //vérification que le mock de sagaInstanceFactory n'appelle q'une fois la méthode create()
        verify(sagaInstanceFactory, times(1)).create(same(checkoutSaga), captor.capture());

        CheckoutSagaData data = captor.getValue();

        //test de la cohérence des données Saga stockées dans CheckoutSagaData
        assertNotNull(checkoutId);
        assertEquals(checkoutId, data.getCheckoutId());
        assertEquals("cust-001", data.getCustomerId());
        assertEquals(2L, data.getItemId());
        assertEquals(2, data.getQuantity());
        assertEquals(new BigDecimal("44.00"), data.getTotalAmount());
    }

    @Test
    void startCheckoutPropagatesSagaCreationFailure() {
        StartCheckoutDTO request = new StartCheckoutDTO(
                "cust-001",
                2L,
                2,
                new BigDecimal("44.00"));

        RuntimeException failure =
                new IllegalStateException("Saga creation failed");

        //le mock déclenche une exception quand appel de la méthode create()
        doThrow(failure)
                .when(sagaInstanceFactory)
                .create(same(checkoutSaga), any(CheckoutSagaData.class));

        //vérification qu'une exception technique est bien remontee, pas masquée par la façade
        RuntimeException thrown = assertThrows(
                RuntimeException.class,
                () -> checkoutFacade.startCheckout(request)
        );

        //vérification que l'exception esquivée par la façade est l'exception originale (pas de transformation=
        assertSame(failure, thrown);

        verify(sagaInstanceFactory, times(1))
                .create(same(checkoutSaga), any(CheckoutSagaData.class));
    }
}
