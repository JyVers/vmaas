package org.acme.rbac.repository.kubernetes;

import jakarta.enterprise.context.ApplicationScoped;

import org.acme.rbac.domain.EnvironmentToken;
import org.acme.rbac.port.EnvironmentTokenIssuer;

import io.kubernetes.client.openapi.ApiClient;
import io.kubernetes.client.openapi.ApiException;
import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.openapi.models.AuthenticationV1TokenRequest;
import io.kubernetes.client.openapi.models.V1TokenRequestSpec;
import io.kubernetes.client.openapi.models.V1TokenRequestStatus;

@ApplicationScoped
public class KubernetesEnvironmentTokenIssuer implements EnvironmentTokenIssuer {
    private static final long TOKEN_LIFETIME_SECONDS = 600;

    private final CoreV1Api coreApi;

    // Uses the shared Kubernetes client for token requests.
    public KubernetesEnvironmentTokenIssuer(ApiClient client) {
        this.coreApi = new CoreV1Api(client);
    }

    // Requests a short-lived token for the namespace's environment ServiceAccount.
    @Override
    public EnvironmentToken issueToken(String namespace) {
        AuthenticationV1TokenRequest request = new AuthenticationV1TokenRequest()
                .spec(new V1TokenRequestSpec().expirationSeconds(TOKEN_LIFETIME_SECONDS));
        try {
            V1TokenRequestStatus status = coreApi.createNamespacedServiceAccountToken(
                    KubernetesEnvironmentRepository.SERVICE_ACCOUNT_NAME, namespace, request)
                    .execute().getStatus();
            if (status == null || status.getToken() == null || status.getToken().isBlank()
                    || status.getExpirationTimestamp() == null) {
                throw new IllegalStateException("Kubernetes returned an incomplete token response");
            }
            return new EnvironmentToken(status.getToken(), status.getExpirationTimestamp().toInstant());
        } catch (ApiException e) {
            throw new IllegalStateException("Could not issue an environment token (Kubernetes status " + e.getCode() + ")");
        }
    }
}
