// Copyright (c) 2023 Orglance Technologies LLP. All rights reserved.
package com.swasthea.access;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuration providing {@link AccessClient} and {@link AccessChecker}
 * for Spring Boot web microservices.
 */
@AutoConfiguration
@ConditionalOnWebApplication
public class SwastheaAccessAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public AccessClient accessClient(
            @Value("${swasthea.access.auth-service-url:http://localhost:8084}") String authServiceUrl,
            @Value("${swasthea.access.internal-service-key:${internal.service.key:}}") String internalServiceKey,
            @Value("${swasthea.access.cache-ttl-seconds:60}") long cacheTtlSeconds) {
        return new AccessClient(authServiceUrl, internalServiceKey, cacheTtlSeconds);
    }

    @Bean
    @ConditionalOnMissingBean
    public AccessChecker accessChecker(AccessClient accessClient) {
        return new AccessChecker(accessClient);
    }
}
