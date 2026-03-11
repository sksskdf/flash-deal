package com.flashdeal.app.infrastructure.adapter.in.graphql;

import graphql.ErrorType;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.schema.DataFetchingEnvironment;
import org.springframework.graphql.execution.DataFetcherExceptionResolverAdapter;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * GraphQL 전역 예외 핸들러
 * 도메인 예외를 표준 GraphQL 에러 응답으로 변환한다.
 */
@Component
public class GraphQLExceptionHandler extends DataFetcherExceptionResolverAdapter {

    @Override
    protected GraphQLError resolveToSingleError(Throwable ex, DataFetchingEnvironment env) {
        if (ex instanceof IllegalArgumentException) {
            return GraphqlErrorBuilder.newError(env)
                    .errorType(ErrorType.ValidationError)
                    .message(ex.getMessage())
                    .extensions(Map.of("code", "VALIDATION_ERROR"))
                    .build();
        }
        if (ex instanceof IllegalStateException) {
            return GraphqlErrorBuilder.newError(env)
                    .errorType(ErrorType.ExecutionAborted)
                    .message(ex.getMessage())
                    .extensions(Map.of("code", "BUSINESS_RULE_VIOLATION"))
                    .build();
        }
        // 알 수 없는 예외는 내부 정보를 노출하지 않음
        return GraphqlErrorBuilder.newError(env)
                .errorType(ErrorType.ExecutionAborted)
                .message("Internal server error")
                .extensions(Map.of("code", "INTERNAL_ERROR"))
                .build();
    }
}
