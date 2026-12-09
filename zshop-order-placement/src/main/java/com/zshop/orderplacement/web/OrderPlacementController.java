package com.zshop.orderplacement.web;

import com.zshop.orderplacement.application.OrderApplicationService;
import com.zshop.orderplacement.application.OrderInformation;
import com.zshop.orderplacement.application.OrderNotFoundException;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/orders")
public class OrderPlacementController {

 private final OrderApplicationService orderApplicationService;

    public OrderPlacementController(OrderApplicationService orderApplicationService) {
        this.orderApplicationService = orderApplicationService;
    }

    @GetMapping("/{orderId}")
    public ResponseEntity<OrderInformation> findByOrderId(@PathVariable Long orderId) {
        OrderInformation info;
        try {
            info = orderApplicationService.obtainOrderById(orderId);
        }catch(OrderNotFoundException orderNotFoundException) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(info);
    }

    @GetMapping("/by-checkout/{checkoutId}")
    public ResponseEntity<OrderInformation> findByCheckoutId(@PathVariable UUID checkoutId) {
        OrderInformation info;
        try {
            info = orderApplicationService.obtainOrderByCheckoutId(checkoutId);
        }catch(OrderNotFoundException orderNotFoundException) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(info);

    }
}
