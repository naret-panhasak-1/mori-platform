package com.mori.security;

import java.util.UUID;

/** Authenticated principal extracted from a validated access token. */
public record AuthUser(UUID id, String role) {
}
