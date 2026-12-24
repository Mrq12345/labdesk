package dev.labdesk.security;

public final class BearerToken {
    private BearerToken() {}

    public static String extract(String header) {
        if (header == null || !header.startsWith("Bearer ")) return null;
        String value = header.substring(7);
        return value.matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}") ? value : null;
    }
}
