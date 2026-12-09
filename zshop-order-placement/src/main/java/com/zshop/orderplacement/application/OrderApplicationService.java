package com.zshop.orderplacement.application;

import com.zshop.orderplacement.domain.Order;
import com.zshop.orderplacement.domain.OrderRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.UUID;

@Service
public class OrderApplicationService {

    private final OrderRepository orderRepository;

    public OrderApplicationService(OrderRepository orderRepository) {
        this.orderRepository = orderRepository;
    }

    public Order createOrder(UUID checkoutId, String customerId, BigDecimal totalAmount) {
        return orderRepository.findByCheckoutId(checkoutId) //garantit l'idempotence métier. si Order existe, un nouvel order n'est pas créé
                .orElseGet(() ->orderRepository.save(
                        Order.create(checkoutId, customerId, totalAmount)
                ));
    }

    public Order approveOrder(Long orderId, UUID checkoutId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        ensureOrderBelongsToCheckoutWorkflow(order, checkoutId);
        order.approve();

        return order;
    }

    public Order rejectOrder(Long orderId, UUID checkoutId, String reason) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));

        ensureOrderBelongsToCheckoutWorkflow(order, checkoutId);
        order.reject(reason);

        return order;
    }

    public OrderInformation obtainOrderById(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new OrderNotFoundException(orderId));
        return new OrderInformation(
                order.getId(),
                order.getCheckoutId(),
                order.getStatus(),
                order.getRejectionReason());
    }

    public OrderInformation obtainOrderByCheckoutId(UUID checkoutId) {
        Order order = orderRepository.findByCheckoutId(checkoutId)
                .orElseThrow(()->new OrderNotFoundException(checkoutId));
        return new OrderInformation(
                order.getId(),
                order.getCheckoutId(),
                order.getStatus(),
                order.getRejectionReason());
    }

    //vérification que l'Order est associé au bon processus - garantit la cohérence Saga
    //protège notamment contre un mauvais message contenant un Order ne correspondant pas au bon workflow
    private void ensureOrderBelongsToCheckoutWorkflow(Order order, UUID checkoutId) {
        if (!Objects.equals(order.getCheckoutId(), checkoutId)) {
            throw new InconsistentOrderException(order.getId(), order.getCheckoutId(), checkoutId);
        }
    }
}
