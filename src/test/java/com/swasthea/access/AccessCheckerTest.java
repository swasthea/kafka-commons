// Copyright (c) 2023 Orglance Technologies LLP. All rights reserved.
package com.swasthea.access;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AccessCheckerTest {

    @Test
    void checksPermissionsAndScopesWithPlainLabelErrorsAndCachesFor60s() {
        RestTemplate rest = mock(RestTemplate.class);
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T10:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };

        String payload1 = """
                {
                  "userId": "u1",
                  "organizationId": "org1",
                  "partnerId": "partner1",
                  "permissions": ["pharmacy", "pharmacy.stock:view"],
                  "permissionLabels": {
                    "pharmacy.stock:view": "View Stock",
                    "pharmacy.stock:receive": "Receive stock"
                  },
                  "scopes": {
                    "STORE": ["store-main"]
                  }
                }
                """;
        when(rest.exchange(contains("/internal/access/users/u1"), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok(payload1));

        AccessClient client = new AccessClient("http://auth.local:8084", "svc-key", Duration.ofSeconds(60), rest, clock);
        AccessChecker checker = new AccessChecker(client);

        checker.requirePermission("u1", "org1", "pharmacy.stock:view");
        checker.requireScope("u1", "org1", AccessChecker.STORE, "store-main");
        assertThat(client.getUserAccess("u1", "org1").getPartnerId()).isEqualTo("partner1");
        @SuppressWarnings("unchecked")
        java.util.Map<String, AccessContext> partnerCache = (java.util.Map<String, AccessContext>)
                org.springframework.test.util.ReflectionTestUtils.getField(client, "cache");
        assertThat(partnerCache).containsKey("org1::partner1::u1");

        assertThatThrownBy(() -> checker.requirePermission("u1", "org1", "pharmacy.stock:receive"))
                .isInstanceOf(AccessForbiddenException.class)
                .hasMessage("You don't have permission to Receive stock");

        assertThatThrownBy(() -> checker.requireScope("u1", "org1", AccessChecker.STORE, "store-er"))
                .isInstanceOf(AccessForbiddenException.class)
                .hasMessage("You don't have access to this store");

        // Within 60s TTL -> cached (still only 1 HTTP call)
        now.set(now.get().plusSeconds(30));
        checker.requirePermission("u1", "org1", "pharmacy.stock:view");
        verify(rest, times(1)).exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class));

        // After 60s TTL -> refreshes
        now.set(now.get().plusSeconds(35));
        checker.requirePermission("u1", "org1", "pharmacy.stock:view");
        verify(rest, times(2)).exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class));

        // Explicit eviction forces refresh
        client.evict("org1", "u1");
        checker.requirePermission("u1", "org1", "pharmacy.stock:view");
        verify(rest, times(3)).exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class));
    }

    @Test
    void rejectsPartnerHeaderThatDoesNotMatchUsersAuthServicePartner() {
        RestTemplate rest = mock(RestTemplate.class);
        String payload = "{\"userId\":\"u1\",\"organizationId\":\"org1\",\"partnerId\":\"partner1\",\"permissions\":[],\"scopes\":{}}";
        when(rest.exchange(anyString(), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok(payload));
        AccessClient client = new AccessClient("http://auth.local", "svc-key", Duration.ofSeconds(60), rest, Clock.systemUTC());
        AccessChecker checker = new AccessChecker(client);

        org.springframework.mock.web.MockHttpServletRequest request = new org.springframework.mock.web.MockHttpServletRequest();
        request.addHeader("X-Partner-Id", "partner2");
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(request));
        try {
            assertThatThrownBy(() -> checker.hasPermission("u1", "org1", "x"))
                    .isInstanceOf(AccessForbiddenException.class)
                    .hasMessageContaining("Partner header");
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
    }
}
