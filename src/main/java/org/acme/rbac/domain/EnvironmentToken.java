package org.acme.rbac.domain;

import java.time.Instant;
import java.util.Objects;

public record EnvironmentToken(String value, Instant expiresAt) {
    public EnvironmentToken(String value, Instant expiresAt) {
        this.value = Objects.requireNonNull(value, "value");
        this.expiresAt = Objects.requireNonNull(expiresAt, "expiresAt");

        if (value.isBlank()) {
            throw new IllegalArgumentException("Environment token must not be blank");
        }
    }

    @Override
    public String toString() {
        return "EnvironmentToken[value=<redacted>, expiresAt=" + expiresAt + "]";
    }
}
