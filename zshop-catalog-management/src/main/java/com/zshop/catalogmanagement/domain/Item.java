package com.zshop.catalogmanagement.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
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

@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "items")
public class Item {

    @Id
    @GeneratedValue(
            strategy = GenerationType.SEQUENCE,
            generator = "items_seq"
    )
    @SequenceGenerator(
            name = "items_seq",
            sequenceName = "items_seq",
            allocationSize = 1
    )
    @Column(name = "id")
    private Long id;

    @Column(name = "name")
    private String name;

    @Column(name = "price")
    private BigDecimal price;

    @Column(name = "available_quantity")
    private Integer availableQuantity;

    @CreatedDate
    @Column(name = "created_at")
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private Instant updatedAt;

    @Version
    @Column(name = "version")
    private Long version;

    protected Item() {}

    private Item(
            String name,
            BigDecimal price,
            Integer availableQuantity
    ) {
        this.name = name;
        this.price = price;
        this.availableQuantity = availableQuantity;
    }

    public static Item create(
            String name,
            BigDecimal price,
            Integer availableQuantity
    ) {
        return new Item(name, price, availableQuantity);
    }

    //3 méthodes de gestion du catalogue non utilisées dans la saga
    public void rename (String newName) {
        if (newName == null || newName.isBlank() || newName.length() > 255) {
            throw new IllegalArgumentException("Item name must contain 1 to 255 characters");
        }
        this.name = newName;
    }

    public void changePrice (BigDecimal newPrice) {
        //signum retourne -1 si le prix est négatif, 0 s'il est =0
        if (newPrice == null || newPrice.signum()<= 0) {
            throw new IllegalArgumentException("Item price must be positive");
        }
        this.price = newPrice;
    }

    //on garde int car la quantité est en int / Integer
    public void adjustStock(int adjustment) {
        //pour le calcul, la conversation en long évite un potentiel dépassement de la capacité d'un entier
        long newQuantity = (long) availableQuantity + adjustment;
        if (newQuantity < 0 || newQuantity > Integer.MAX_VALUE) {
            throw new InvalidStockAdjustmentException(id, availableQuantity, adjustment);
        }
        this.availableQuantity = (int) newQuantity;
    }


    //les 2 méthodes suivantes sont utilisées dans le workflow Saga
    public void reserve(Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException(
                    "Reservation quantity must be greater than zero"
            );
        }

        if (availableQuantity < quantity) {
            throw new InsufficientStockException(
                    id,
                    availableQuantity,
                    quantity
            );
        }

        availableQuantity -= quantity;
    }

    public void restore(Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new IllegalArgumentException(
                    "Restored quantity must be greater than zero"
            );
        }

        availableQuantity += quantity;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public Integer getAvailableQuantity() {
        return availableQuantity;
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
