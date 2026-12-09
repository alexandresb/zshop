package com.zshop.orderplacement.domain;

import jakarta.persistence.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

@Entity
@Table(name = "orders")
@EntityListeners(AuditingEntityListener.class)
public class Order {


    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "orders_seq")
    @SequenceGenerator(
            name = "orders_seq",
            sequenceName = "orders_seq",
            allocationSize = 1
    )
    @Column(name = "id")
    private Long id;

    @Column(name = "checkout_id")
    private UUID checkoutId;

    @Column(name = "customer_id")
    private String customerId;

    @Column(name = "total_amount")
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private OrderStatus status;

    @Column(name="rejection_reason")
    private String rejectionReason;

    @CreatedDate //annotation d'audit JPA capturant quant l'entité a été créée
    @Column(name = "created_at")
    private Instant createdAt;

    @LastModifiedDate //capture quand a eu lieu la dernière modification de l'entité
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    @Column(name = "version")
    private Long version;

    protected Order() {}

    private Order(UUID checkoutId, String customerId, BigDecimal totalAmount) {
        this.checkoutId = checkoutId;
        this.customerId = customerId;
        this.totalAmount = totalAmount;
        this.status = OrderStatus.PENDING;
    }

    //fabrique d'Order (factory method)
    public static Order create(UUID checkoutId, String customerId, BigDecimal totalAmount) {
        return new Order(checkoutId, customerId, totalAmount);
    }

    public void approve() {
        if (status == OrderStatus.APPROVED) return;
        if (status == OrderStatus.REJECTED) {
            throw new IllegalStateException("Cannot approve a rejected order");
        }
        status = OrderStatus.APPROVED;
    }

    public void reject(String reason) {
        //Le rejet doit être toujours accompagnée d'une raison
        //deplus, évite un rejet de la reply reçue par l'orchestrateur du fait d'une raison non assignéee
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Rejection reason must not be blank");
        }
        if (status == OrderStatus.REJECTED) {
            //garantie de l'idempotence métier au niveau de la raison du rejet
            if (!Objects.equals(rejectionReason, reason)) {
                throw new IllegalStateException(
                        "Order %s already rejected with reason %s; received %s"
                                .formatted(id, rejectionReason, reason));
            }
            return;
        }
        //le rejet par la saga n'est autorisé que pour un Order encore PENDING
        if (status != OrderStatus.PENDING) {
            throw new IllegalStateException(
                    "Cannot reject order %s with status %s"
                    .formatted(id, status)
            );
        }
        rejectionReason = reason;
        status = OrderStatus.REJECTED;
    }

    public Long getId() {
        return id;
    }

    public UUID getCheckoutId() {
        return checkoutId;
    }

    public String getCustomerId() {
        return customerId;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public OrderStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Long getVersion() {
        return version;
    }
}
