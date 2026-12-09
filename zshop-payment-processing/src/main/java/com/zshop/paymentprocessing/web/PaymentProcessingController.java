package com.zshop.paymentprocessing.web;

import com.zshop.paymentprocessing.application.PaymentProcessingFacade;
import com.zshop.paymentprocessing.web.request.PaymentWebhookRequest;
import com.zshop.paymentprocessing.application.PendingInformation;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/payments")
public class PaymentProcessingController {

   private final PaymentProcessingFacade paymentProcessingFacade;

    public PaymentProcessingController(PaymentProcessingFacade paymentProcessingFacade) {
        this.paymentProcessingFacade = paymentProcessingFacade;
    }

    //la validation du corps de la requête protège du traitement d'une requête DECLINED sans raison indiquée
    // pour éviter que l'orchestrateur reçoive une reply "DECLINED" sans motif de rejet considérée comme incohérente
    @PostMapping("/{paymentId}/webhook")
    public ResponseEntity<Void> handleWebHook(@PathVariable Long paymentId,
                                              @Valid @RequestBody PaymentWebhookRequest request) {
        switch(request.status()){
            case AUTHORIZED -> paymentProcessingFacade.authorizePayment(paymentId);
            case DECLINED -> paymentProcessingFacade.declinePayment(paymentId, request.reason());
        }
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/by-checkout/{checkoutId}")
    public ResponseEntity<PendingInformation> getPaymentInformation(@PathVariable UUID checkoutId) {
       PendingInformation info = paymentProcessingFacade.obtainPaymentInformation(checkoutId);
       if(info == null){
           return ResponseEntity.notFound().build();
       }
        return ResponseEntity.ok(info);
    }
}
