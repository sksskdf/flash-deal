package com.flashdeal.app.infrastructure.adapter.in.graphql;

import com.flashdeal.app.application.port.in.GetInventoryUseCase;
import com.flashdeal.app.application.port.in.GetOrderUseCase;
import com.flashdeal.app.application.port.in.GetProductUseCase;
import com.flashdeal.app.domain.inventory.Inventory;
import com.flashdeal.app.domain.order.Order;
import com.flashdeal.app.domain.order.OrderId;
import com.flashdeal.app.domain.product.Product;
import com.flashdeal.app.domain.product.ProductId;
import org.reactivestreams.Publisher;
import org.springframework.graphql.data.method.annotation.Argument;
import org.springframework.graphql.data.method.annotation.SubscriptionMapping;
import org.springframework.stereotype.Controller;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Sinks;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * GraphQL Subscription 리졸버
 * 실시간 상품/재고/주문 상태 변경을 WebSocket으로 스트리밍한다.
 */
@Controller
public class SubscriptionResolver {

    private final GetProductUseCase getProductUseCase;
    private final GetInventoryUseCase getInventoryUseCase;
    private final GetOrderUseCase getOrderUseCase;

    // 상품별 Sink - 상품 상태 변경 이벤트 스트림
    private final Map<String, Sinks.Many<Product>> productSinks = new ConcurrentHashMap<>();
    // 상품별 Sink - 재고 변경 이벤트 스트림
    private final Map<String, Sinks.Many<Inventory>> inventorySinks = new ConcurrentHashMap<>();
    // 주문별 Sink - 주문 상태 변경 이벤트 스트림
    private final Map<String, Sinks.Many<Order>> orderSinks = new ConcurrentHashMap<>();

    public SubscriptionResolver(
            GetProductUseCase getProductUseCase,
            GetInventoryUseCase getInventoryUseCase,
            GetOrderUseCase getOrderUseCase) {
        this.getProductUseCase = getProductUseCase;
        this.getInventoryUseCase = getInventoryUseCase;
        this.getOrderUseCase = getOrderUseCase;
    }

    @SubscriptionMapping
    public Publisher<Product> productStatusChanged(@Argument String productId) {
        Sinks.Many<Product> sink = productSinks.computeIfAbsent(
                productId, k -> Sinks.many().multicast().onBackpressureBuffer());

        // 초기 상태를 즉시 전송한 후 변경 이벤트를 스트리밍
        Flux<Product> initial = getProductUseCase.getProduct(new ProductId(productId)).flux();
        Flux<Product> updates = sink.asFlux();

        return initial.concatWith(updates)
                .doFinally(signal -> cleanupProductSink(productId));
    }

    @SubscriptionMapping
    public Publisher<Inventory> inventoryChanged(@Argument String productId) {
        Sinks.Many<Inventory> sink = inventorySinks.computeIfAbsent(
                productId, k -> Sinks.many().multicast().onBackpressureBuffer());

        Flux<Inventory> initial = getInventoryUseCase.getInventoryByProductId(new ProductId(productId)).flux();
        Flux<Inventory> updates = sink.asFlux();

        return initial.concatWith(updates)
                .doFinally(signal -> cleanupInventorySink(productId));
    }

    @SubscriptionMapping
    public Publisher<Order> orderStatusChanged(@Argument String orderId) {
        Sinks.Many<Order> sink = orderSinks.computeIfAbsent(
                orderId, k -> Sinks.many().multicast().onBackpressureBuffer());

        Flux<Order> initial = getOrderUseCase.getOrder(new OrderId(orderId)).flux();
        Flux<Order> updates = sink.asFlux();

        return initial.concatWith(updates)
                .doFinally(signal -> cleanupOrderSink(orderId));
    }

    // === 이벤트 발행 메서드 (서비스 레이어에서 호출) ===

    public void publishProductStatusChanged(Product product) {
        String productId = product.productId().value();
        Sinks.Many<Product> sink = productSinks.get(productId);
        if (sink != null) {
            sink.tryEmitNext(product);
        }
    }

    public void publishInventoryChanged(Inventory inventory) {
        String productId = inventory.productId().value();
        Sinks.Many<Inventory> sink = inventorySinks.get(productId);
        if (sink != null) {
            sink.tryEmitNext(inventory);
        }
    }

    public void publishOrderStatusChanged(Order order) {
        String orderId = order.orderId().value();
        Sinks.Many<Order> sink = orderSinks.get(orderId);
        if (sink != null) {
            sink.tryEmitNext(order);
        }
    }

    private void cleanupProductSink(String productId) {
        Sinks.Many<Product> sink = productSinks.get(productId);
        if (sink != null && sink.currentSubscriberCount() == 0) {
            productSinks.remove(productId);
        }
    }

    private void cleanupInventorySink(String productId) {
        Sinks.Many<Inventory> sink = inventorySinks.get(productId);
        if (sink != null && sink.currentSubscriberCount() == 0) {
            inventorySinks.remove(productId);
        }
    }

    private void cleanupOrderSink(String orderId) {
        Sinks.Many<Order> sink = orderSinks.get(orderId);
        if (sink != null && sink.currentSubscriberCount() == 0) {
            orderSinks.remove(orderId);
        }
    }
}
