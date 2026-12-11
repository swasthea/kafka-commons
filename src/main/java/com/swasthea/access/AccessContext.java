// Copyright (c) 2023 Orglance Technologies LLP. All rights reserved.
package com.swasthea.access;

import java.time.Instant;
import java.util.*;

/**
 * Cached snapshot of a user's merged permissions, human-readable labels, and assigned scopes.
 */
public class AccessContext {

    private final String userId;
    private final String organizationId;
    private final String partnerId;
    private final Set<String> permissions;
    private final Map<String, String> permissionLabels;
    private final Map<String, Set<String>> scopes;
    private final Instant fetchedAt;

    public AccessContext(String userId,
                         String organizationId,
                         Collection<String> permissions,
                         Map<String, String> permissionLabels,
                         Map<String, ? extends Collection<String>> scopes,
                         Instant fetchedAt) {
        this(userId, organizationId, null, permissions, permissionLabels, scopes, fetchedAt);
    }

    public AccessContext(String userId,
                         String organizationId,
                         String partnerId,
                         Collection<String> permissions,
                         Map<String, String> permissionLabels,
                         Map<String, ? extends Collection<String>> scopes,
                         Instant fetchedAt) {
        this.userId = userId;
        this.organizationId = organizationId;
        this.partnerId = partnerId;
        this.permissions = permissions == null ? Set.of() : Collections.unmodifiableSet(new LinkedHashSet<>(permissions));
        this.permissionLabels = permissionLabels == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(permissionLabels));
        Map<String, Set<String>> scopeMap = new LinkedHashMap<>();
        if (scopes != null) {
            scopes.forEach((k, v) -> {
                if (k != null && v != null) {
                    scopeMap.put(k.toUpperCase(Locale.ROOT), Collections.unmodifiableSet(new LinkedHashSet<>(v)));
                }
            });
        }
        this.scopes = Collections.unmodifiableMap(scopeMap);
        this.fetchedAt = fetchedAt != null ? fetchedAt : Instant.now();
    }

    public String getUserId() { return userId; }
    public String getOrganizationId() { return organizationId; }
    public String getPartnerId() { return partnerId; }
    public Set<String> getPermissions() { return permissions; }
    public Map<String, String> getPermissionLabels() { return permissionLabels; }
    public Map<String, Set<String>> getScopes() { return scopes; }
    public Instant getFetchedAt() { return fetchedAt; }

    public boolean hasPermission(String key) {
        return key != null && permissions.contains(key);
    }

    public boolean hasScope(String scopeType, String scopeId) {
        if (scopeType == null || scopeId == null) return false;
        Set<String> ids = scopes.get(scopeType.trim().toUpperCase(Locale.ROOT));
        return ids != null && ids.contains(scopeId);
    }

    public String labelFor(String key) {
        if (key == null) return "";
        String label = permissionLabels.get(key);
        if (label != null && !label.isBlank()) return label;
        return humanize(key);
    }

    public static String humanize(String key) {
        if (key == null || key.isBlank()) return "";
        String[] parts = key.replace(':', ' ').replace('.', ' ').replace('_', ' ').trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            String p = parts[i];
            if (p.isEmpty()) continue;
            if (!sb.isEmpty()) sb.append(' ');
            if (i == 0) {
                sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1).toLowerCase(Locale.ROOT));
            } else {
                sb.append(p.toLowerCase(Locale.ROOT));
            }
        }
        return sb.toString();
    }
}
