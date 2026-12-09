package com.zshop.checkout.application;



import com.zshop.checkout.messaging.saga.CheckoutSaga;
import com.zshop.checkout.messaging.saga.CheckoutSagaData;
import io.eventuate.tram.sagas.orchestration.SagaInstanceFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class CheckoutFacade {

    private final CheckoutSaga checkoutSaga;
    private final SagaInstanceFactory sagaInstanceFactory;

    public CheckoutFacade(CheckoutSaga checkoutSaga, SagaInstanceFactory sagaInstanceFactory) {
        this.checkoutSaga = checkoutSaga;
        this.sagaInstanceFactory = sagaInstanceFactory;
    }

    @Transactional
    public UUID startCheckout(StartCheckoutDTO startCheckoutDTO) {
        UUID checkoutId = UUID.randomUUID();

        //initialisation de l'état de la saga
        CheckoutSagaData sagaData = new CheckoutSagaData(
                checkoutId,
                startCheckoutDTO.customerId(),
                startCheckoutDTO.itemId(),
                startCheckoutDTO.quantity(),
                startCheckoutDTO.totalAmount()
        );

        //démarrage de la saga
        sagaInstanceFactory.create(checkoutSaga, sagaData);

        return checkoutId;

    }

}
