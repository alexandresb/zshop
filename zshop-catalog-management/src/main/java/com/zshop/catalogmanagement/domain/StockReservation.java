package com.zshop.catalogmanagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "stock_reservations")
public class StockReservation {

    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "stock_reservations_seq"
    )
    @SequenceGenerator(
            name = "stock_reservations_seq",
            sequenceName = "stock_reservations_seq",
            allocationSize = 1
    )
    @Column(name = "reservation_id")
    private Long reservationId;

    @Column(name = "checkout_id")
    private UUID checkoutId;

    //chargement explicite de l'entité associée que si nécessaire.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "item_id")
    private Item item;

    @Column(name = "quantity")
    private Integer quantity;

    @CreatedDate
    @Column(name = "created_at")
    private Instant createdAt;

    protected StockReservation() {}

    private StockReservation(
            UUID checkoutId,
            Item item,
            Integer quantity
    ) {
        this.checkoutId = checkoutId;
        this.item = item;
        this.quantity = quantity;
    }

    public static StockReservation create(
            UUID checkoutId,
            Item item,
            Integer quantity
    ) {
        return new StockReservation(
                checkoutId,
                item,
                quantity
        );
    }

    public Long getReservationId() {
        return reservationId;
    }

    public UUID getCheckoutId() {
        return checkoutId;
    }

    public Item getItem() {
        return item;
    }

    public Long getItemId() {
        return item.getId();
    }

    public Integer getQuantity() {
        return quantity;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

}
