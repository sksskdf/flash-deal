package com.flashdeal.app.application.service;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.flashdeal.app.application.port.in.ConfirmInventoryUseCase;
import com.flashdeal.app.application.port.in.CreateInventoryUseCase;
import com.flashdeal.app.application.port.in.GetInventoryUseCase;
import com.flashdeal.app.application.port.in.ReleaseInventoryUseCase;
import com.flashdeal.app.application.port.in.ReserveInventoryUseCase;
import com.flashdeal.app.application.port.out.InventoryRepository;
import com.flashdeal.app.domain.inventory.Inventory;
import com.flashdeal.app.domain.inventory.InventoryId;
import com.flashdeal.app.domain.inventory.Policy;
import com.flashdeal.app.domain.inventory.Quantity;
import com.flashdeal.app.domain.inventory.Stock;
import com.flashdeal.app.domain.product.ProductId;
import com.flashdeal.app.infrastructure.adapter.out.cache.RedisCacheAdapter;

import reactor.core.publisher.Mono;

/**
 * Inventory Application Service
 */
@Service
public class InventoryService implements
        CreateInventoryUseCase,
        GetInventoryUseCase,
        ReserveInventoryUseCase,
        ConfirmInventoryUseCase,
        ReleaseInventoryUseCase {

    private final InventoryRepository inventoryRepository;
    private final RedisCacheAdapter redisCacheAdapter;

    public InventoryService(InventoryRepository inventoryRepository, RedisCacheAdapter redisCacheAdapter) {
        this.inventoryRepository = inventoryRepository;
        this.redisCacheAdapter = redisCacheAdapter;
    }

    @Override
    public Mono<Inventory> createInventory(CreateInventoryCommand command) {
        InventoryId inventoryId = new InventoryId(UUID.randomUUID().toString());

        Stock stock = new Stock(
                new Quantity(command.totalQuantity()),
                new Quantity(0),
                new Quantity(command.totalQuantity()),
                new Quantity(0));

        Policy policy = new Policy(
                command.lowStockThreshold(),
                command.reservationTimeout(),
                command.maxPurchaseQuantity());

        Inventory inventory = new Inventory(
                inventoryId,
                command.productId(),
                stock,
                policy);

        return inventoryRepository.save(inventory)
                .flatMap(saved -> redisCacheAdapter
                        .setInventory(saved.productId(), saved.stock().available().value())
                        .thenReturn(saved));
    }

    @Override
    public Mono<Inventory> getInventory(InventoryId inventoryId) {
        return inventoryRepository.findById(inventoryId)
                .switchIfEmpty(Mono.error(new IllegalArgumentException("Inventory not found: " + inventoryId)));
    }

    @Override
    public Mono<Inventory> getInventoryByProductId(ProductId productId) {
        return inventoryRepository.findByProductId(productId)
                .switchIfEmpty(
                        Mono.error(new IllegalArgumentException("Inventory not found for product: " + productId)));
    }

    @Override
    public Mono<Void> reserve(ReserveInventoryCommand command) {
        String lockId = UUID.randomUUID().toString();
        String resourceId = command.productId().value();

        return redisCacheAdapter.acquireLock(resourceId, lockId)
                .flatMap(locked -> {
                    if (!locked) {
                        return Mono.error(new IllegalStateException("Could not acquire lock for product: " + resourceId));
                    }
                    return redisCacheAdapter.safeDecrementInventory(command.productId(), command.quantity(), lockId)
                            .onErrorResume(ex -> redisCacheAdapter.releaseLock(resourceId, lockId)
                                    .then(Mono.error(ex)))
                            .flatMap(remaining -> persistReserveInventory(command)
                                    .doFinally(signal -> redisCacheAdapter.releaseLock(resourceId, lockId).subscribe()));
                });
    }

    private Mono<Void> persistReserveInventory(ReserveInventoryCommand command) {
        return inventoryRepository.findByProductId(command.productId())
                .switchIfEmpty(Mono
                        .error(new IllegalArgumentException("Inventory not found for product: " + command.productId())))
                .flatMap(inventory -> {
                    validateInventoryForReservation(inventory, command.quantity());
                    Inventory updated = inventory.reserve(new Quantity(command.quantity()));
                    return inventoryRepository.save(updated);
                })
                .then();
    }

    private void validateInventoryForReservation(Inventory inventory, int quantity) {
        if (!inventory.policy().isValidPurchaseQuantity(new Quantity(quantity))) {
            throw new IllegalArgumentException(
                    "Invalid purchase quantity: " + quantity +
                            " (max: " + inventory.policy().maxPurchasePerUser() + ")");
        }
        if (inventory.stock().outOfStock()) {
            throw new IllegalStateException("Product is out of stock");
        }
    }

    @Override
    public Mono<Void> confirm(ConfirmInventoryCommand command) {
        return inventoryRepository.findByProductId(command.productId())
                .switchIfEmpty(Mono
                        .error(new IllegalArgumentException("Inventory not found for product: " + command.productId())))
                .flatMap(inventory -> {
                    Inventory updated = inventory.confirm(new Quantity(command.quantity()));
                    return inventoryRepository.save(updated);
                })
                .then();
    }

    @Override
    public Mono<Void> release(ReleaseInventoryCommand command) {
        return inventoryRepository.findByProductId(command.productId())
                .switchIfEmpty(Mono
                        .error(new IllegalArgumentException("Inventory not found for product: " + command.productId())))
                .flatMap(inventory -> {
                    Inventory updated = inventory.release(new Quantity(command.quantity()));
                    return inventoryRepository.save(updated)
                            .flatMap(saved -> redisCacheAdapter
                                    .incrementInventory(saved.productId(), command.quantity())
                                    .thenReturn(saved));
                })
                .then();
    }
}
