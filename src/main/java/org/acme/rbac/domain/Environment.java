package org.acme.rbac.domain;

import java.util.Objects;
import java.util.regex.Pattern;

public record Environment(String userId, String namespaceName, EnvironmentStatus status) {
    private static final Pattern DNS_LABEL =
            Pattern.compile("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?");

    public Environment(String userId, String namespaceName,
                       EnvironmentStatus status) {
        this.userId = Objects.requireNonNull(userId, "userId");
        this.namespaceName = Objects.requireNonNull(namespaceName, "namespaceName");
        this.status = Objects.requireNonNull(status, "status");

        if (userId.isBlank()) {
            throw new IllegalArgumentException("User ID must not be blank");
        }

        if (!DNS_LABEL.matcher(namespaceName).matches()) {
            throw new IllegalArgumentException("Namespace name must be a valid DNS label");
        }
    }
}
