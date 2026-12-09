package com.zshop.catalogmanagement.application;

import com.zshop.catalogmanagement.domain.Item;
import com.zshop.catalogmanagement.domain.ItemRepository;
import com.zshop.catalogmanagement.domain.StockReservation;
import com.zshop.catalogmanagement.domain.StockReservationRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class CatalogApplicationService {

    private final ItemRepository itemRepository;
    private final StockReservationRepository stockReservationRepository;

    public CatalogApplicationService(ItemRepository itemRepository, StockReservationRepository stockReservationRepository
    ) {
        this.itemRepository = itemRepository;
        this.stockReservationRepository = stockReservationRepository;
    }

    //les 3 méthodes suivantes destinées uniquement cas d'usage http, sont annotées @Transactional
    @Transactional
    public Item createItem(String name, BigDecimal price, int initialQuantity) {
        return itemRepository.save(Item.create(name, price, initialQuantity));
    }

    @Transactional(readOnly = true)
    public List<Item> findAllItems() {
        return itemRepository.findAll(Sort.by("id"));
    }

    @Transactional(readOnly = true)
    public Item findItem(Long itemId) {
        return itemRepository.findById(itemId)
                .orElseThrow(() -> new ItemNotFoundException(itemId));
    }

    @Transactional
    public Item updateItem(Long itemId, String name, BigDecimal price, Integer stockAdjustment) {
        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ItemNotFoundException(itemId));

        if (name != null) {
            item.rename(name);
        }
        if (price != null) {
            item.changePrice(price);
        }
        if (stockAdjustment != null) {
            item.adjustStock(stockAdjustment);
        }

        return item;
    }

  //Les méthodes suivantes ne sont pas transactionnelles car elle interviennent dans la chaine de consommation saga
  //pour laquelle les transactions sont géreés par ETS
    public StockReservation reserveStock(UUID checkoutId, Long itemId, Integer quantity) {

        //on vérifie si une réservation existe déjà pour le workflow (même checkoutId)
        StockReservation existingReservation = stockReservationRepository
                                                .findByCheckoutId(checkoutId)
                                                .orElse(null);
        //si la réservation existe, on valide son idempotence : il faut que la réservation existante
        //ait la même quantité et le même itemId que le nouvelle réservation à créer.
        if (existingReservation != null) {
            return validateExistingReservation(
                    existingReservation,
                    itemId,
                    quantity
            );
        }

        return createStockReservation(
                checkoutId,
                itemId,
                quantity
        );
    }

    //libération du stock
    public void releaseStock(UUID checkoutId, Long reservationId) {
        StockReservation reservation =
                stockReservationRepository
                        .findByCheckoutId(checkoutId)
                        .orElse(null);

        //garantie de l'idempotence métier. si le stock est déjà libéré alors on ne retourne rien
        //no-op
        if (reservation == null) {
            return;
        }

        if (!Objects.equals(
                reservation.getReservationId(),
                reservationId
        )) {
            throw new InconsistentStockReleaseException(reservationId,
                    reservation.getReservationId(),
                    checkoutId);
        }


        //Sinon on reprovisionne la quantité pour l'item concerné et on supprime la résa
        Item item = reservation.getItem();

        item.restore(reservation.getQuantity());

        stockReservationRepository.delete(reservation);
    }

    private StockReservation createStockReservation(UUID checkoutId, Long itemId, Integer quantity) {

        Item item = itemRepository.findById(itemId)
                .orElseThrow(() -> new ItemNotFoundException(itemId));

        item.reserve(quantity);

        StockReservation reservation =
                StockReservation.create(
                        checkoutId,
                        item,
                        quantity
                );

        return stockReservationRepository.save(reservation);
    }

    //en cas de retry d'une réservation pour un workflow donné on vérifie l'idempotence de la réservation demandée
    private StockReservation validateExistingReservation(
            StockReservation existingReservation,
            Long requestedItemId,
            Integer requestedQuantity
    ) {

        Long existingItemId = existingReservation.getItemId();
        Integer existingQuantity = existingReservation.getQuantity();

        if (!existingItemId.equals(requestedItemId) || !existingQuantity.equals(requestedQuantity)) {

            //exception levée décrivant une incohérence dans le cas d'usage
            throw new InconsistentStockReservationException(
                    existingReservation.getCheckoutId(),
                    existingItemId,
                    existingQuantity,
                    requestedItemId,
                    requestedQuantity
            );
        }

        return existingReservation;
    }
}