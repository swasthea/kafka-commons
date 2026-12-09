// Copyright (c) 2023 Orglance Technologies LLP. All rights reserved.
package com.swasthea.access;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Fetches and caches (60s TTL by default) a user's merged permissions and work-location
 * scopes from {@code authService}.
 */
@Slf4j
public class AccessClient {

    private final String authServiceBaseUrl;
    private final String internalServiceKey;
    private final Duration cacheTtl;
    private final RestTemplate restTemplate;
    private final Clock clock;
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ConcurrentHashMap<String, AccessContext> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> partnerByTenantUser = new ConcurrentHashMap<>();

    public AccessClient(String authServiceBaseUrl, String internalServiceKey, long cacheTtlSeconds) {
        this(authServiceBaseUrl, internalServiceKey, Duration.ofSeconds(Math.max(cacheTtlSeconds, 1)),
                new RestTemplate(), Clock.systemUTC());
    }

    public AccessClient(String authServiceBaseUrl,
                        String internalServiceKey,
                        Duration cacheTtl,
                        RestTemplate restTemplate,
                        Clock clock) {
        this.authServiceBaseUrl = trimTrailingSlash(authServiceBaseUrl);
        this.internalServiceKey = internalServiceKey == null ? "" : internalServiceKey;
        this.cacheTtl = cacheTtl != null ? cacheTtl : Duration.ofSeconds(60);
        this.restTemplate = restTemplate != null ? restTemplate : new RestTemplate();
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    public AccessContext getUserAccess(String userId, String organizationId) {
        if (userId == null || userId.isBlank()) {
            return new AccessContext(null, organizationId, null, List.of(), Map.of(), Map.of(), clock.instant());
        }
        String tenantUser = (organizationId == null ? "" : organizationId) + "::" + userId;
        String forwardedPartnerId = currentPartnerHeader();
        String knownPartnerId = partnerByTenantUser.get(tenantUser);
        if (knownPartnerId != null) {
            rejectPartnerMismatch(forwardedPartnerId, knownPartnerId);
            AccessContext cached = cache.get(cacheKey(organizationId, knownPartnerId, userId));
            if (cached != null && Duration.between(cached.getFetchedAt(), clock.instant()).compareTo(cacheTtl) < 0) return cached;
        }
        Instant now = clock.instant();
        AccessContext fresh = fetchFromAuthService(userId, organizationId, now);
        rejectPartnerMismatch(forwardedPartnerId, fresh.getPartnerId());
        if (fresh.getPartnerId() != null && !fresh.getPartnerId().isBlank()) {
            partnerByTenantUser.put(tenantUser, fresh.getPartnerId());
            cache.put(cacheKey(organizationId, fresh.getPartnerId(), userId), fresh);
        }
        return fresh;
    }

    public void evict(String organizationId, String userId) {
        if (userId == null) return;
        String tenantUser = (organizationId == null ? "" : organizationId) + "::" + userId;
        String partnerId = partnerByTenantUser.remove(tenantUser);
        if (partnerId != null) cache.remove(cacheKey(organizationId, partnerId, userId));
    }

    public void evictAll() {
        cache.clear();
        partnerByTenantUser.clear();
    }

    private AccessContext fetchFromAuthService(String userId, String organizationId, Instant now) {
        String encodedUser = URLEncoder.encode(userId, StandardCharsets.UTF_8);
        StringBuilder url = new StringBuilder(authServiceBaseUrl)
                .append("/internal/access/users/")
                .append(encodedUser);
        if (organizationId != null && !organizationId.isBlank()) {
            url.append("?organizationId=").append(URLEncoder.encode(organizationId, StandardCharsets.UTF_8));
        }

        HttpHeaders headers = new HttpHeaders();
        if (!internalServiceKey.isBlank()) {
            headers.set("X-Internal-Service-Key", internalServiceKey);
        }

        ResponseEntity<String> resp = restTemplate.exchange(
                url.toString(), HttpMethod.GET, new HttpEntity<>(headers), String.class);
        return parseResponse(userId, organizationId, resp.getBody(), now);
    }

    private AccessContext parseResponse(String fallbackUserId, String fallbackOrgId, String body, Instant now) {
        try {
            JsonNode root = objectMapper.readTree(body == null ? "{}" : body);
            String uid = root.hasNonNull("userId") ? root.get("userId").asText() : fallbackUserId;
            String orgId = root.hasNonNull("organizationId") ? root.get("organizationId").asText() : fallbackOrgId;
            String partnerId = root.hasNonNull("partnerId") ? root.get("partnerId").asText() : null;

            Set<String> permissions = new LinkedHashSet<>();
            if (root.has("permissions") && root.get("permissions").isArray()) {
                for (JsonNode p : root.get("permissions")) {
                    if (!p.isNull()) permissions.add(p.asText());
                }
            }

            Map<String, String> labels = new LinkedHashMap<>();
            if (root.has("permissionLabels") && root.get("permissionLabels").isObject()) {
                Iterator<Map.Entry<String, JsonNode>> fields = root.get("permissionLabels").fields();
                while (fields.hasNext()) {
                    Map.Entry<String, JsonNode> e = fields.next();
                    if (!e.getValue().isNull()) {
                        labels.put(e.getKey(), e.getValue().asText());
                    }
                }
            }

            Map<String, Set<String>> scopes = new LinkedHashMap<>();
            if (root.has("scopes") && root.get("scopes").isObject()) {
                Iterator<Map.Entry<String, JsonNode>> fields = root.get("scopes").fields();
                while (fields.hasNext()) {
                    Map.Entry<String, JsonNode> e = fields.next();
                    if (e.getValue().isArray()) {
                        Set<String> ids = new LinkedHashSet<>();
                        for (JsonNode item : e.getValue()) {
                            if (!item.isNull()) ids.add(item.asText());
                        }
                        scopes.put(e.getKey().toUpperCase(Locale.ROOT), ids);
                    }
                }
            }

            return new AccessContext(uid, orgId, partnerId, permissions, labels, scopes, now);
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to parse access payload from authService", ex);
        }
    }

    private static String cacheKey(String organizationId, String partnerId, String userId) {
        return (organizationId == null ? "" : organizationId) + "::" +
                (partnerId == null ? "" : partnerId) + "::" + userId;
    }

    private static String currentPartnerHeader() {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) return null;
        HttpServletRequest request = attrs.getRequest();
        String value = request.getHeader("X-Partner-Id");
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void rejectPartnerMismatch(String forwardedPartnerId, String userPartnerId) {
        if (forwardedPartnerId != null && !forwardedPartnerId.equals(userPartnerId)) {
            throw new AccessForbiddenException("Partner header does not match the user's partner");
        }
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) return "";
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }
}
