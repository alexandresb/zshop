package com.zshop.checkout.web;

import com.zshop.checkout.application.CheckoutFacade;
import com.zshop.checkout.application.StartCheckoutDTO;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("checkouts")
public class CheckoutController {

    private final CheckoutFacade checkoutFacade;

    public CheckoutController(CheckoutFacade checkoutFacade) {
        this.checkoutFacade = checkoutFacade;
    }

    @PostMapping
    public ResponseEntity<CheckoutResponse> submitCheckout(@Valid @RequestBody CheckoutRequest checkoutRequest) {
        StartCheckoutDTO startCheckoutDTO =
                new StartCheckoutDTO(checkoutRequest.customerId(),
                checkoutRequest.itemId(), checkoutRequest.quantity(), checkoutRequest.totalAmount());
        UUID checkoutId = checkoutFacade.startCheckout(startCheckoutDTO);

        return ResponseEntity.accepted().body(new CheckoutResponse(checkoutId));
    }
}
