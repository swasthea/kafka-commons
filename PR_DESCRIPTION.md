# Configurable access and partner-level administration

## Summary

This work continues configurable access with partner-scoped role management and the platform-admin login. The platform administrator is stored in the existing users collection. admin-ui now uses the real authService login and refresh flow; mock-token handling has been removed, and first login requires a password change.

## Deployment and merge notes

- Merge authService #198 first, then this authService change (#200), kafka-commons #18, specialityService #66, admin-ui #156 and admin-ui-module, web-ui #735, then the remotes.
- Configure PLATFORM_ADMIN_USERNAME (defaults to admin), PLATFORM_ADMIN_PASSWORD, and INTERNAL_SERVICE_KEY. In development only, the platform password defaults to admin123; production requires a non-default password.
- The Java test command uses `MAVEN_OPTS=-Djdk.attach.allowAttachSelf=true` and the Byte Buddy javaagent at `/home/orglance/.m2/repository/net/bytebuddy/byte-buddy-agent/1.14.19/byte-buddy-agent-1.14.19.jar`.

## Gateway review

admin-ui uses VITE_API_BASE_URL for authService API access. The apiGateway JWT filter forwards a verified bearer token and only adds organization/partner headers when the JWT contains those claims, so it does not overwrite the tenant headers with empty values for PLATFORM_ADMIN. The gateway currently has no explicit routes for `/rest/api/roles/**`, `/catalog/**`, `/permissions/**`, `/scope-types/**`, `/access-audit/**`, or `/partners/*/modules`; add routes if the deployment points the admin UI at the gateway rather than authService directly.

## Access-control changes

Anonymous access has been removed from protected access-management handlers; anonymous requests receive 401. PLATFORM_ADMIN is required for platform-level tenant selection and platform-only administration. Hospital role management requires `settings.roles:manage` in the caller partner.
