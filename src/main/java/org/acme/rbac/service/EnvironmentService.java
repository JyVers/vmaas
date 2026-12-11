package org.acme.rbac.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import jakarta.enterprise.context.ApplicationScoped;

import org.acme.rbac.domain.Environment;
import org.acme.rbac.domain.EnvironmentStatus;
import org.acme.rbac.domain.EnvironmentToken;
import org.acme.rbac.port.EnvironmentRepository;
import org.acme.rbac.port.EnvironmentRepository.NamespaceState;
import org.acme.rbac.port.EnvironmentRepository.ResourceAlreadyExistsException;
import org.acme.rbac.port.EnvironmentRepository.ResourceState;
import org.acme.rbac.port.EnvironmentTokenIssuer;

@ApplicationScoped
public class EnvironmentService {
    private final EnvironmentRepository environments;
    private final EnvironmentTokenIssuer tokens;

    public EnvironmentService(EnvironmentRepository environments, EnvironmentTokenIssuer tokens) {
        this.environments = environments;
        this.tokens = tokens;
    }

    public CreateResult create(String userId) {
        String namespaceName = deriveNamespaceNameFromUserId(userId);
        NamespaceState namespace;
        boolean created;
        try {
            namespace = environments.createNamespace(namespaceName, userId);
            created = true;
        } catch (ResourceAlreadyExistsException e) {
            namespace = environments.getNamespace(namespaceName)
                    .orElseThrow(() -> new IllegalStateException("Namespace disappeared during provisioning"));
            created = false;
        }

        if (!isOwnedBy(namespace, userId) || namespace.terminating()) {
            throw new IllegalStateException("Cannot provision an unowned or terminating namespace");
        }
        ensureResource("ServiceAccount", () -> environments.getServiceAccount(namespaceName),
                () -> environments.createServiceAccount(namespaceName));
        ensureResource("Role", () -> environments.getRole(namespaceName),
                () -> environments.createRole(namespaceName));
        ensureResource("RoleBinding", () -> environments.getRoleBinding(namespaceName),
                () -> environments.createRoleBinding(namespaceName));

        return new CreateResult(new Environment(userId, namespaceName, EnvironmentStatus.READY), created);
    }

    public Optional<Environment> get(String userId) {
        String namespaceName = deriveNamespaceNameFromUserId(userId);
        return environments.getNamespace(namespaceName)
                .filter(namespace -> isOwnedBy(namespace, userId))
                .map(namespace -> new Environment(userId, namespaceName, environmentStatus(namespaceName, namespace)));
    }

    public boolean delete(String userId) {
        String namespaceName = deriveNamespaceNameFromUserId(userId);
        return environments.getNamespace(namespaceName)
                .filter(namespace -> isOwnedBy(namespace, userId))
                .map(namespace -> namespace.terminating() || environments.deleteNamespace(namespaceName, namespace.uid()))
                .orElse(false);
    }

    public EnvironmentToken issueToken(String userId) {
        String namespaceName = deriveNamespaceNameFromUserId(userId);
        NamespaceState namespace = environments.getNamespace(namespaceName)
                .filter(current -> isOwnedBy(current, userId))
                .orElseThrow(() -> new NoSuchElementException("Environment not found"));
        if (environmentStatus(namespaceName, namespace) != EnvironmentStatus.READY) {
            throw new IllegalStateException("Environment is not ready for token issuance");
        }
        return tokens.issueToken(namespaceName);
    }

    private EnvironmentStatus environmentStatus(String namespaceName, NamespaceState namespace) {
        if (namespace.terminating()) {
            return EnvironmentStatus.TERMINATING;
        }
        boolean ready = environments.getServiceAccount(namespaceName) == ResourceState.MATCHING
                && environments.getRole(namespaceName) == ResourceState.MATCHING
                && environments.getRoleBinding(namespaceName) == ResourceState.MATCHING;
        return ready ? EnvironmentStatus.READY : EnvironmentStatus.PROVISIONING;
    }

    private static void ensureResource(String kind, Supplier<ResourceState> read, Runnable create) {
        ResourceState state = read.get();
        if (state == ResourceState.MISSING) {
            try {
                create.run();
                return;
            } catch (ResourceAlreadyExistsException e) {
                state = read.get();
            }
        }
        if (state != ResourceState.MATCHING) {
            throw new IllegalStateException(kind + " does not match the environment configuration");
        }
    }

    private static boolean isOwnedBy(NamespaceState namespace, String userId) {
        return namespace.managed() && userId.equals(namespace.ownerUserId());
    }

    private static String deriveNamespaceNameFromUserId(String userId) {
        Objects.requireNonNull(userId, "userId");
        if (userId.isBlank()) {
            throw new IllegalArgumentException("User ID must not be blank");
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(userId.getBytes(StandardCharsets.UTF_8));
            return "vmaas-" + HexFormat.of().formatHex(hash, 0, 20);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is unavailable", e);
        }
    }

    public record CreateResult(Environment environment, boolean created) {}
}
