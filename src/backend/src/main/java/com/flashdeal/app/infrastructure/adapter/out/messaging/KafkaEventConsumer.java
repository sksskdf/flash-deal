package com.flashdeal.app.infrastructure.adapter.out.messaging;

import com.flashdeal.app.application.port.in.CancelOrderUseCase;
import com.flashdeal.app.application.port.in.CompletePaymentUseCase;
import com.flashdeal.app.application.port.in.ConfirmInventoryUseCase;
import com.flashdeal.app.application.port.in.GetInventoryUseCase;
import com.flashdeal.app.application.port.in.GetOrderUseCase;
import com.flashdeal.app.application.port.in.ReleaseInventoryUseCase;
import com.flashdeal.app.application.port.in.ReserveInventoryUseCase;
import com.flashdeal.app.application.port.out.ProductRepository;
import com.flashdeal.app.domain.order.OrderId;
import com.flashdeal.app.domain.product.DealStatus;
import com.flashdeal.app.domain.product.ProductId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.Map;

@Component
public class KafkaEventConsumer {

    private final GetOrderUseCase getOrderUseCase;
    private final ReserveInventoryUseCase reserveInventoryUseCase;
    private final CompletePaymentUseCase completePaymentUseCase;
    private final ConfirmInventoryUseCase confirmInventoryUseCase;
    private final CancelOrderUseCase cancelOrderUseCase;
    private final ReleaseInventoryUseCase releaseInventoryUseCase;
    private final GetInventoryUseCase getInventoryUseCase;
    private final ProductRepository productRepository;

    private static final Logger logger = LoggerFactory.getLogger(KafkaEventConsumer.class);

    public KafkaEventConsumer(GetOrderUseCase getOrderUseCase,
                              ReserveInventoryUseCase reserveInventoryUseCase,
                              CompletePaymentUseCase completePaymentUseCase,
                              ConfirmInventoryUseCase confirmInventoryUseCase,
                              CancelOrderUseCase cancelOrderUseCase,
                              ReleaseInventoryUseCase releaseInventoryUseCase,
                              GetInventoryUseCase getInventoryUseCase,
                              ProductRepository productRepository) {
        this.getOrderUseCase = getOrderUseCase;
        this.reserveInventoryUseCase = reserveInventoryUseCase;
        this.completePaymentUseCase = completePaymentUseCase;
        this.confirmInventoryUseCase = confirmInventoryUseCase;
        this.cancelOrderUseCase = cancelOrderUseCase;
        this.releaseInventoryUseCase = releaseInventoryUseCase;
        this.getInventoryUseCase = getInventoryUseCase;
        this.productRepository = productRepository;
    }

    /**
     * 주문 생성 이벤트 수신 - 주문 상태 로깅 및 모니터링
     */
    @KafkaListener(topics = "order.created", groupId = "flashdeal-group")
    public void handleOrderCreated(@Payload Map<String, Object> event,
                                   @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                   @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                                   @Header(KafkaHeaders.OFFSET) long offset,
                                   Acknowledgment acknowledgment) {
        String orderIdStr = (String) event.get("orderId");
        logger.info("OrderCreated event received: orderId={}, partition={}, offset={}", orderIdStr, partition, offset);
        acknowledgment.acknowledge();
    }

    /**
     * 결제 완료 이벤트 수신 - 결제 완료 처리 및 재고 확정
     */
    @KafkaListener(topics = "payment.completed", groupId = "flashdeal-group")
    public void handlePaymentCompleted(@Payload Map<String, Object> event,
                                       @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                       @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                                       @Header(KafkaHeaders.OFFSET) long offset,
                                       Acknowledgment acknowledgment) {
        logger.info("PaymentCompleted event received: {}", event);

        try {
            String orderIdStr = (String) event.get("orderId");
            String transactionId = (String) event.get("transactionId");
            OrderId orderId = new OrderId(orderIdStr);

            CompletePaymentUseCase.CompletePaymentCommand command =
                    new CompletePaymentUseCase.CompletePaymentCommand(orderId, transactionId);

            completePaymentUseCase.completePayment(command)
                    .doOnSuccess(order -> {
                        acknowledgment.acknowledge();
                        logger.info("PaymentCompleted processed: orderId={}", orderIdStr);
                    })
                    .doOnError(error -> logger.error("Error processing PaymentCompleted: orderId={}", orderIdStr, error))
                    .subscribe();

        } catch (Exception e) {
            logger.error("Error processing PaymentCompleted event: {}", event, e);
        }
    }

    /**
     * 재고 예약 이벤트 수신 - 재고 수준 확인 후 상품 상태 갱신
     */
    @KafkaListener(topics = "inventory.reserved", groupId = "flashdeal-group")
    public void handleInventoryReserved(@Payload Map<String, Object> event,
                                        @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                        @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                                        @Header(KafkaHeaders.OFFSET) long offset,
                                        Acknowledgment acknowledgment) {
        logger.info("InventoryReserved event received: {}", event);

        try {
            String productIdStr = (String) event.get("productId");
            ProductId productId = new ProductId(productIdStr);

            getInventoryUseCase.getInventoryByProductId(productId)
                    .flatMap(inventory -> {
                        if (inventory.stock().outOfStock()) {
                            // 재고 소진 → 상품 상태를 SOLDOUT으로 전환
                            return productRepository.findById(productId)
                                    .flatMap(product -> {
                                        try {
                                            return productRepository.save(product.transitionTo(DealStatus.SOLDOUT));
                                        } catch (IllegalStateException e) {
                                            // 이미 SOLDOUT/ENDED 상태이면 무시
                                            return Mono.just(product);
                                        }
                                    });
                        }
                        return Mono.empty();
                    })
                    .doOnSuccess(v -> {
                        acknowledgment.acknowledge();
                        logger.info("InventoryReserved processed: productId={}", productIdStr);
                    })
                    .doOnError(error -> logger.error("Error processing InventoryReserved: productId={}", productIdStr, error))
                    .switchIfEmpty(Mono.fromRunnable(acknowledgment::acknowledge))
                    .subscribe();

        } catch (Exception e) {
            logger.error("Error processing InventoryReserved event: {}", event, e);
        }
    }

    /**
     * 주문 취소 이벤트 수신 - 재고 해제 (이미 OrderService에서 처리되므로 로깅 전용)
     */
    @KafkaListener(topics = "order.cancelled", groupId = "flashdeal-group")
    public void handleOrderCancelled(@Payload Map<String, Object> event,
                                     @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
                                     @Header(KafkaHeaders.RECEIVED_PARTITION) int partition,
                                     @Header(KafkaHeaders.OFFSET) long offset,
                                     Acknowledgment acknowledgment) {
        String orderIdStr = (String) event.get("orderId");
        String reason = (String) event.get("reason");
        logger.info("OrderCancelled event received: orderId={}, reason={}", orderIdStr, reason);
        acknowledgment.acknowledge();
    }
}
