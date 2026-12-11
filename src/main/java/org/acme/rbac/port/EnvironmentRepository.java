package org.acme.rbac.port;

import java.util.Optional;

public interface EnvironmentRepository {
    Optional<NamespaceState> getNamespace(String name);
    NamespaceState createNamespace(String name, String userId);
    boolean deleteNamespace(String name, String uid);

    ResourceState getServiceAccount(String namespace);
    void createServiceAccount(String namespace);

    ResourceState getRole(String namespace);
    void createRole(String namespace);

    ResourceState getRoleBinding(String namespace);
    void createRoleBinding(String namespace);

    record NamespaceState(String uid, boolean managed, String ownerUserId, boolean terminating) {}

    enum ResourceState {
        MISSING,
        MATCHING,
        MISMATCHED
    }

    class ResourceAlreadyExistsException extends RuntimeException {
        public ResourceAlreadyExistsException(String resource) {
            super(resource + " already exists");
        }
    }
}
