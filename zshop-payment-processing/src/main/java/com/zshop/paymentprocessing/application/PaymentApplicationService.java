package com.zshop.paymentprocessing.application;

import com.zshop.paymentprocessing.domain.Payment;
import com.zshop.paymentprocessing.domain.PaymentRepository;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;
import java.util.UUID;

@Service
public class PaymentApplicationService {
    private final PaymentRepository paymentRepository;
    public PaymentApplicationService(PaymentRepository paymentRepository) {
        this.paymentRepository = paymentRepository;
    }

    public Payment createPendingPayment(
            UUID checkoutId,
            BigDecimal amount
    ) {
        Payment existingPayment = paymentRepository.findByCheckoutId(checkoutId)
                                                    .orElse(null);

        //si un paiement en attente existe déjà pour le checkoutId du fait d'un retry
        // on valide que le montant reçu est bien identique à celui du paiement existant
        if (existingPayment != null) {
            return validateExistingPayment(existingPayment, amount);
        }
        //création d'un pending payement si aucune exception levée ou si pas de paiement existant pour ce checkoutId
        return createPayment(checkoutId, amount);
    }


    public PaymentTransition authorizePayment(Long paymentId) {
        //retourne une instance Payement managée par JPA (objet dans le contexte de persistance
        Payment pendingPayment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));

        boolean changed = pendingPayment.authorize();//application de la mise à jour du statut en fin de transaction
        return new PaymentTransition(pendingPayment, changed);
    }

    public PaymentTransition declinePayment(Long paymentId, String reason) {
        Payment pendingPayment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new PaymentNotFoundException(paymentId));

        boolean changed = pendingPayment.decline(reason);
        return new PaymentTransition(pendingPayment,changed);
    }

    public Payment getPaymentByCheckoutId(UUID checkoutId) {
        return paymentRepository.findByCheckoutId(checkoutId)
                .orElse(null);


    }

    private Payment createPayment(UUID checkoutId, BigDecimal amount) {
        //simulation de l'appel d'un PSP externe
        //si amount >= 10 000 une exception est levée
        PspSession pspSession = callPsp(amount);

        Payment payment = Payment.createPending(
                checkoutId,
                amount,
                pspSession.providerReference(),
                pspSession.redirectUrl()
        );

        return paymentRepository.save(payment);
    }

    private Payment validateExistingPayment(
            Payment existingPayment,
            BigDecimal requestedAmount
    ) {
        //compareTo pour que une différence d'échelle (ex :44.0 et 44.000) ne retourne pas false (à la différence d'equals())
        if (existingPayment.getAmount()
                .compareTo(requestedAmount) != 0) {
            //si le montant est différent on lève une exception
            throw new InconsistentPendingPaymentException(
                    existingPayment.getCheckoutId(),
                    existingPayment.getAmount(),
                    requestedAmount
            );
        }
        //sinon on retourne le paiement existant
        return existingPayment;
    }

    //record interne utilisé dans la simulation d'un appel au PSP externe
    private record PspSession(String providerReference, String redirectUrl) {}

    private PspSession callPsp(BigDecimal amount) {
        if (amount.compareTo(new BigDecimal("10000")) >= 0) {
            throw new PspSessionCreationException();
        }

        String providerReference = "SIM-" + UUID.randomUUID();
        String redirectUrl = "http://localhost:11001/mock-psp/" + providerReference;

        return new PspSession(providerReference, redirectUrl);
    }
}
