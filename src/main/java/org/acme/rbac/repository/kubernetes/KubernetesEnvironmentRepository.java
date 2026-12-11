package org.acme.rbac.repository.kubernetes;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;

import org.acme.rbac.port.EnvironmentRepository;

import io.kubernetes.client.openapi.ApiClient;
import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.apis.RbacAuthorizationV1Api;
import io.kubernetes.client.openapi.models.RbacV1Subject;
import io.kubernetes.client.openapi.models.V1DeleteOptions;
import io.kubernetes.client.openapi.models.V1Namespace;
import io.kubernetes.client.openapi.models.V1ObjectMeta;
import io.kubernetes.client.openapi.models.V1PolicyRule;
import io.kubernetes.client.openapi.models.V1Preconditions;
import io.kubernetes.client.openapi.models.V1Role;
import io.kubernetes.client.openapi.models.V1RoleBinding;
import io.kubernetes.client.openapi.models.V1RoleRef;
import io.kubernetes.client.openapi.models.V1ServiceAccount;

@ApplicationScoped
public class KubernetesEnvironmentRepository implements EnvironmentRepository {
    static final String SERVICE_ACCOUNT_NAME = "vmaas-user";
    private static final String ROLE_NAME = "vmaas-user";
    private static final String ROLE_BINDING_NAME = "vmaas-user";
    private static final String MANAGED_BY_LABEL = "app.kubernetes.io/managed-by";
    private static final String OWNER_ANNOTATION = "vmaas.io/user-id";
    private static final String RBAC_API_GROUP = "rbac.authorization.k8s.io";
    private static final List<String> POD_VERBS = List.of("get", "list", "watch");

    private final CoreV1Api coreApi;
    private final RbacAuthorizationV1Api rbacApi;

    // Shares one Kubernetes client across namespace and RBAC operations.
    public KubernetesEnvironmentRepository(ApiClient client) {
        coreApi = new CoreV1Api(client);
        rbacApi = new RbacAuthorizationV1Api(client);
    }

    // Reads one namespace and exposes its ownership markers and lifecycle state.
    @Override
    public Optional<NamespaceState> getNamespace(String name) {
        return callKubernetes(
            Operation.READ, 
            "Namespace", 
            Optional.empty(),
            () -> Optional.of(namespaceState(coreApi.readNamespace(name).execute()))
        );
    }

    // Creates one namespace with the VMaaS management label and owner annotation.
    @Override
    public NamespaceState createNamespace(String name, String userId) {
        V1Namespace exceptedNamespace = new V1Namespace().metadata(new V1ObjectMeta().name(name)
                .putLabelsItem(MANAGED_BY_LABEL, "vmaas")
                .putAnnotationsItem(OWNER_ANNOTATION, userId));
        return callKubernetes(
            Operation.CREATE, 
            "Namespace", 
            null,
            () -> namespaceState(coreApi.createNamespace(exceptedNamespace).execute())
        );
    }

    // Requests deletion of a namespace only if its UID still matches.
    @Override
    public boolean deleteNamespace(String name, String uid) {
        Objects.requireNonNull(uid, "Namespace UID");
        return callKubernetes(
            Operation.DELETE, 
            "Namespace", 
            false, 
            () -> {
                var request = coreApi.deleteNamespace(name)
                        .body(new V1DeleteOptions().preconditions(new V1Preconditions().uid(uid)))
                        .buildCall(null);
                // Kubernetes can return the terminating Namespace rather than a Status.
                coreApi.getApiClient().execute(request);
                return true;
            }
        );
    }

    // Checks whether the fixed ServiceAccount exists in the namespace.
    @Override
    public ResourceState getServiceAccount(String namespace) {
        return callKubernetes(
            Operation.READ, 
            "ServiceAccount", 
            ResourceState.MISSING, () -> {
                coreApi.readNamespacedServiceAccount(SERVICE_ACCOUNT_NAME, namespace).execute();
                return ResourceState.MATCHING;
            }
        );
    }

    // Creates the fixed ServiceAccount with automatic token mounting disabled.
    @Override
    public void createServiceAccount(String namespace) {
        V1ServiceAccount exceptedServiceAccount = new V1ServiceAccount()
                .metadata(new V1ObjectMeta().name(SERVICE_ACCOUNT_NAME))
                .automountServiceAccountToken(false);
        callKubernetes(
            Operation.CREATE, 
            "ServiceAccount", 
            null,
            () -> coreApi.createNamespacedServiceAccount(namespace, exceptedServiceAccount).execute());
    }

    // Checks whether the fixed Role exists in the namespace.
    @Override
    public ResourceState getRole(String namespace) {
        return callKubernetes(
            Operation.READ, 
            "Role", 
            ResourceState.MISSING, () -> {
                rbacApi.readNamespacedRole(ROLE_NAME, namespace).execute();
                return ResourceState.MATCHING;
            }
        );
    }

    // Creates the Role granting read-only access to Pods in the namespace.
    @Override
    public void createRole(String namespace) {
        V1Role exceptedRole = new V1Role().metadata(new V1ObjectMeta().name(ROLE_NAME))
                .addRulesItem(new V1PolicyRule().apiGroups(List.of("")).resources(List.of("pods")).verbs(POD_VERBS));
        callKubernetes(
            Operation.CREATE, 
            "Role", 
            null,
            () -> rbacApi.createNamespacedRole(namespace, exceptedRole).execute());
    }

    // Checks whether the fixed RoleBinding exists in the namespace.
    @Override
    public ResourceState getRoleBinding(String namespace) {
        return callKubernetes(
            Operation.READ, 
            "RoleBinding", 
            ResourceState.MISSING, () -> {
                rbacApi.readNamespacedRoleBinding(ROLE_BINDING_NAME, namespace).execute();
                return ResourceState.MATCHING;
            }
        );
    }

    // Creates the binding that grants the environment Role to its ServiceAccount.
    @Override
    public void createRoleBinding(String namespace) {
        V1RoleBinding exceptedRoleBinding = new V1RoleBinding().metadata(new V1ObjectMeta().name(ROLE_BINDING_NAME))
                .roleRef(new V1RoleRef().apiGroup(RBAC_API_GROUP).kind("Role").name(ROLE_NAME))
                .addSubjectsItem(new RbacV1Subject().kind("ServiceAccount").name(SERVICE_ACCOUNT_NAME)
                        .namespace(namespace));
        callKubernetes(
            Operation.CREATE, 
            "RoleBinding", 
            null,
            () -> rbacApi.createNamespacedRoleBinding(namespace, exceptedRoleBinding).execute()
        );
    }

    // Maps Kubernetes namespace metadata to the facts the service needs for ownership checks.
    private static NamespaceState namespaceState(V1Namespace namespace) {
        V1ObjectMeta metadata = namespace.getMetadata();
        boolean managed = metadata.getLabels() != null && "vmaas".equals(metadata.getLabels().get(MANAGED_BY_LABEL));
        String owner = metadata.getAnnotations() == null ? null : metadata.getAnnotations().get(OWNER_ANNOTATION);
        return new NamespaceState(metadata.getUid(), managed, owner, metadata.getDeletionTimestamp() != null);
    }

    /**
     * Executes a Kubernetes request and translates API errors into repository results.
     *
     * @param operation the kind of operation, which determines how HTTP errors are handled
     * @param resource the resource kind used in error messages
     * @param missing the value to return on HTTP 404 for reads and deletes; ignored for creates
     * @param call the Kubernetes request to execute
     * @return the request result, or {@code missing} when a read or delete returns HTTP 404
     */
    private static <T> T callKubernetes(Operation operation, String resource, T missing, KubernetesCall<T> call) {
        try {
            return call.execute();
        } catch (ApiException e) {
            if (e.getCode() == 404 && operation != Operation.CREATE) {
                return missing;
            }
            if (e.getCode() == 409 && operation == Operation.CREATE) {
                throw new ResourceAlreadyExistsException(resource);
            }
            throw new IllegalStateException("Could not " + operation.name().toLowerCase(Locale.ROOT)
                    + " " + resource + " (Kubernetes status " + e.getCode() + ")");
        }
    }

    private enum Operation {
        READ,
        CREATE,
        DELETE
    }

    @FunctionalInterface
    private interface KubernetesCall<T> {
        // Runs one Kubernetes request and returns its result.
        T execute() throws ApiException;
    }
}
