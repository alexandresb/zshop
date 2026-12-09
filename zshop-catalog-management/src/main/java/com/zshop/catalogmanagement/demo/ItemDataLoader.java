package com.zshop.catalogmanagement.demo;

import com.zshop.catalogmanagement.domain.Item;
import com.zshop.catalogmanagement.domain.ItemRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

/*
composant Spring chargé conditionnellement si la propriété de configuration
zshop.catalog.testdata.enabled est déclarée avec la valeur true.
Insère un jeu de données de tests
 */
@Component
@ConditionalOnProperty(name="zshop.catalog.testdata.enabled", havingValue = "true")
public class ItemDataLoader {
    private final ItemRepository itemRepository;

    public ItemDataLoader(ItemRepository itemRepository) {
        this.itemRepository = itemRepository;
    }

    //listener déclenché une fois l'application prête (phase de démarrage terminée)
    //lorsque le démarrage est terminée le container envoie un event ApplicationReadyEvent
    // déclenchant notamment cette méthode listener load()
    @EventListener(ApplicationReadyEvent.class)
    public void load() {
        itemRepository.deleteAll(); // pour partir d'un jeu de données vide et éviter les violations de contrainte d'unicité
        var item1 = Item.create("figurine Kamen Rider", new BigDecimal("299.99"),99);
        var item2 = Item.create("biographie Michael Mann",new BigDecimal("22.00"), 4);
        itemRepository.saveAll(List.of(item1,item2)); //sauvegarde au sein de la même transaction

    }
}
