package com.flashdeal.app.infrastructure.config;

import com.mongodb.reactivestreams.client.MongoClient;
import com.mongodb.reactivestreams.client.MongoClients;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.config.AbstractReactiveMongoConfiguration;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.index.ReactiveIndexOperations;
import org.springframework.data.mongodb.repository.config.EnableReactiveMongoRepositories;
import org.springframework.lang.NonNull;

import static java.util.Objects.requireNonNull;

@Configuration
@EnableReactiveMongoRepositories(basePackages = "com.flashdeal.app.infrastructure.adapter.out.persistence")
public class MongoConfig extends AbstractReactiveMongoConfiguration {

    @Value("${spring.data.mongodb.database}")
    private String databaseName;

    @Value("${spring.data.mongodb.uri}")
    private String mongoUri;

    @Override
    @NonNull
    protected String getDatabaseName() {
        return requireNonNull(databaseName);
    }

    @Override
    @NonNull
    public MongoClient reactiveMongoClient() {
        MongoClient client = MongoClients.create(requireNonNull(mongoUri));
        return requireNonNull(client);
    }

    @Bean
    public ReactiveMongoTemplate reactiveMongoTemplate() {
        return new ReactiveMongoTemplate(reactiveMongoClient(), getDatabaseName());
    }

    @PostConstruct
    public void ensureIndexes() {
        ReactiveMongoTemplate template = reactiveMongoTemplate();

        // orders: idempotencyKey 유니크 인덱스 (중복 주문 방지)
        ReactiveIndexOperations orderIdx = template.indexOps("orders");
        orderIdx.ensureIndex(new Index().on("idempotencyKey", Sort.Direction.ASC).unique()).subscribe();
        // orders: status + createdAt 복합 인덱스 (타임아웃 쿼리 성능)
        orderIdx.ensureIndex(new Index().on("status", Sort.Direction.ASC).on("createdAt", Sort.Direction.ASC)).subscribe();
        // orders: userId 인덱스 (사용자별 주문 조회)
        orderIdx.ensureIndex(new Index().on("user.id", Sort.Direction.ASC)).subscribe();

        // inventory: productId 유니크 인덱스
        ReactiveIndexOperations inventoryIdx = template.indexOps("inventories");
        inventoryIdx.ensureIndex(new Index().on("productId", Sort.Direction.ASC).unique()).subscribe();

        // products: status + schedule.startsAt 복합 인덱스 (상태 전환 스케줄러 성능)
        ReactiveIndexOperations productIdx = template.indexOps("products");
        productIdx.ensureIndex(new Index().on("status", Sort.Direction.ASC).on("schedule.startsAt", Sort.Direction.ASC)).subscribe();
        productIdx.ensureIndex(new Index().on("status", Sort.Direction.ASC).on("schedule.endsAt", Sort.Direction.ASC)).subscribe();
    }
}
