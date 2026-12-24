package dev.labdesk.security;

import dev.labdesk.common.ApiError;

public record CurrentUser(long id, String username, String role) {
    public boolean admin() {
        return "ADMIN".equals(role);
    }

    public void requireAdmin() {
        if (!admin()) throw ApiError.forbidden();
    }

    public void requireOwnerOrAdmin(long owner) {
        if (!admin() && id != owner) throw ApiError.forbidden();
    }
}
