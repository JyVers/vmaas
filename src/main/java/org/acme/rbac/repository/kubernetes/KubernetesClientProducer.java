package org.acme.rbac.repository.kubernetes;

import java.io.IOException;

import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

import io.kubernetes.client.openapi.ApiClient;
import io.kubernetes.client.util.Config;

class KubernetesClientProducer {
    // Configures the shared Kubernetes client from the pod's in-cluster credentials.
    @Produces
    @Singleton
    ApiClient kubernetesClient() {
        try {
            return Config.fromCluster();
        } catch (IOException e) {
            throw new IllegalStateException("Could not configure the in-cluster Kubernetes client", e);
        }
    }
}
