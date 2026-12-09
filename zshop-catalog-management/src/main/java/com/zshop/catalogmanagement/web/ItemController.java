package com.zshop.catalogmanagement.web;

import com.zshop.catalogmanagement.application.CatalogApplicationService;
import com.zshop.catalogmanagement.domain.Item;
import com.zshop.catalogmanagement.web.request.CreateItemRequest;
import com.zshop.catalogmanagement.web.request.UpdateItemRequest;
import com.zshop.catalogmanagement.web.response.ItemResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/items")
public class ItemController {

    private final CatalogApplicationService catalogApplicationService;

    public ItemController(CatalogApplicationService catalogApplicationService) {
        this.catalogApplicationService = catalogApplicationService;
    }

    @PostMapping
    public ResponseEntity<ItemResponse> createItem(@Valid @RequestBody CreateItemRequest createItemRequest) {
        Item item = catalogApplicationService.createItem(createItemRequest.name(),
                                                        createItemRequest.price(),
                                                        createItemRequest.initialQuantity());
        //création de l'entête location de la réponse
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{itemId}")
                .buildAndExpand(item.getId())
                .toUri();

        return ResponseEntity.created(location).body(ItemResponse.from(item));
    }

    @GetMapping
    public List<ItemResponse> findAllItems() {
        return catalogApplicationService.findAllItems()
                .stream()
                .map(ItemResponse::from)
                .toList();
    }

    @GetMapping("/{itemId}")
    public ItemResponse findItem(@PathVariable Long itemId) {
        return ItemResponse.from(catalogApplicationService.findItem(itemId));
    }

    @PatchMapping("/{itemId}")
    public ItemResponse updateItem(@PathVariable Long itemId, @Valid @RequestBody UpdateItemRequest updateItemRequest) {
        Item updatedItem = catalogApplicationService.updateItem(itemId,
                                                                updateItemRequest.name(),
                                                                updateItemRequest.price(),
                                                                updateItemRequest.stockAdjustment());
        return ItemResponse.from(updatedItem);
    }
}
