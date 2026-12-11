// Copyright (c) 2023 Orglance Technologies LLP. All rights reserved.
package com.swasthea.access;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.Map;

/**
 * Shared backend enforcement helper.
 *
 * <p>Services use {@code requirePermission("pharmacy.stock:receive")} and
 * {@code requireScope(AccessChecker.STORE, storeId)}. Missing permissions throw
 * {@link AccessForbiddenException} (HTTP 403) with a plain-language message naming
 * the missing permission's label.</p>
 */
public class AccessChecker {

    public static final String STORE = "STORE";
    public static final String WARD = "WARD";
    public static final String DEPARTMENT = "DEPARTMENT";
    public static final String OT_ROOM = "OT_ROOM";
    public static final String LAB_SECTION = "LAB_SECTION";

    private static final Map<String, String> SCOPE_LABELS = Map.of(
            STORE, "store",
            WARD, "ward",
            DEPARTMENT, "department",
            OT_ROOM, "OT room",
            LAB_SECTION, "lab section"
    );

    private final AccessClient client;

    public AccessChecker(AccessClient client) {
        this.client = client;
    }

    public void requirePermission(String permissionKey) {
        requirePermission(currentHeader("X-User-Id"), currentHeader("X-Organization-Id"), permissionKey);
    }

    public void requirePermission(String userId, String organizationId, String permissionKey) {
        AccessContext ctx = client.getUserAccess(userId, organizationId);
        if (!ctx.hasPermission(permissionKey)) {
            String label = ctx.labelFor(permissionKey);
            throw new AccessForbiddenException(
                    "You don't have permission to " + label,
                    permissionKey,
                    label);
        }
    }

    public boolean hasPermission(String permissionKey) {
        return hasPermission(currentHeader("X-User-Id"), currentHeader("X-Organization-Id"), permissionKey);
    }

    public boolean hasPermission(String userId, String organizationId, String permissionKey) {
        if (userId == null || userId.isBlank()) return false;
        return client.getUserAccess(userId, organizationId).hasPermission(permissionKey);
    }

    public void requireScope(String scopeType, String scopeId) {
        requireScope(currentHeader("X-User-Id"), currentHeader("X-Organization-Id"), scopeType, scopeId);
    }

    public void requireScope(String userId, String organizationId, String scopeType, String scopeId) {
        AccessContext ctx = client.getUserAccess(userId, organizationId);
        if (!ctx.hasScope(scopeType, scopeId)) {
            String typeLabel = scopeType == null
                    ? "location"
                    : SCOPE_LABELS.getOrDefault(scopeType.trim().toUpperCase(), scopeType.toLowerCase().replace('_', ' '));
            throw new AccessForbiddenException("You don't have access to this " + typeLabel);
        }
    }

    public boolean hasScope(String scopeType, String scopeId) {
        return hasScope(currentHeader("X-User-Id"), currentHeader("X-Organization-Id"), scopeType, scopeId);
    }

    public boolean hasScope(String userId, String organizationId, String scopeType, String scopeId) {
        if (userId == null || userId.isBlank()) return false;
        return client.getUserAccess(userId, organizationId).hasScope(scopeType, scopeId);
    }

    private static String currentHeader(String name) {
        if (!(RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs)) {
            return null;
        }
        HttpServletRequest req = attrs.getRequest();
        String v = req.getHeader(name);
        return (v == null || v.isBlank()) ? null : v.trim();
    }
}
