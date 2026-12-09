package com.zshop.paymentprocessing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "payments")
@EntityListeners(AuditingEntityListener.class)
public class Payment {

    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "payments_seq"
    )
    @SequenceGenerator(
            name = "payments_seq",
            sequenceName = "payments_seq",
            allocationSize = 1
    )
    @Column(name = "id")
    private Long id;

    @Column(name = "checkout_id")
    private UUID checkoutId;

    @Column(name = "amount")
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    private PaymentStatus status;

    @Column(name = "provider_reference")
    private String providerReference;

    @Column(name = "redirect_url")
    private String redirectUrl;

    @Column(name = "failure_reason")
    private String failureReason;

    @CreatedDate
    @Column(name = "created_at")
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    @Column(name = "version")
    private Long version;

    protected Payment() {
    }

    private Payment(
            UUID checkoutId,
            BigDecimal amount,
            String providerReference,
            String redirectUrl
    ) {
        this.checkoutId = checkoutId;
        this.amount = amount;
        this.providerReference = providerReference;
        this.redirectUrl = redirectUrl;
        this.status = PaymentStatus.PENDING;
    }

    public static Payment createPending(
            UUID checkoutId,
            BigDecimal amount,
            String providerReference,
            String redirectUrl
    ) {
        return new Payment(
                checkoutId,
                amount,
                providerReference,
                redirectUrl
        );
    }

    public boolean authorize() {
        if (status == PaymentStatus.AUTHORIZED) {
            return false;
        }

        //permet l'application du semantic lock -cf : https://microservices.io/post/microservices/2019/07/09/developing-sagas-part-1.html#what-is-the-semantic-lock-counter-measure
        if (status != PaymentStatus.PENDING) {
            throw new IllegalStateException(
                    "Cannot authorize payment %s with status %s"
                            .formatted(id, status)
            );
        }

        status = PaymentStatus.AUTHORIZED;
        return true;
    }

    public boolean decline(String reason) {
        //une raison doit être obligatoirement fournie
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException( //exception due à un arg invalide
                    "Payment decline reason must not be blank"
            );
        }

        if (status == PaymentStatus.DECLINED) {
            return false;
        }

        if (status != PaymentStatus.PENDING) {
            throw new IllegalStateException( // exception indiquant une icompatibilité avec l'état actuel
                    "Cannot decline payment %s with status %s"
                            .formatted(id, status)
            );
        }

        status = PaymentStatus.DECLINED;
        failureReason = reason;
        return true;
    }

    public Long getId() {
        return id;
    }

    public UUID getCheckoutId() {
        return checkoutId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public PaymentStatus getStatus() {
        return status;
    }

    public String getProviderReference() {
        return providerReference;
    }

    public String getRedirectUrl() {
        return redirectUrl;
    }

    public String getFailureReason() {
        return failureReason;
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
