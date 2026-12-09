// Copyright (c) 2023 Orglance Technologies LLP. All rights reserved.
package com.swasthea.access;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Thrown when a user lacks the required permission or work-location scope.
 * Maps to HTTP 403 with a plain-language message naming the missing permission label.
 */
@ResponseStatus(HttpStatus.FORBIDDEN)
public class AccessForbiddenException extends RuntimeException {

    private final String permissionKey;
    private final String permissionLabel;

    public AccessForbiddenException(String message) {
        this(message, null, null);
    }

    public AccessForbiddenException(String message, String permissionKey, String permissionLabel) {
        super(message);
        this.permissionKey = permissionKey;
        this.permissionLabel = permissionLabel;
    }

    public String getPermissionKey() {
        return permissionKey;
    }

    public String getPermissionLabel() {
        return permissionLabel;
    }
}
