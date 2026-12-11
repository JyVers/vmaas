package org.acme;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import io.kubernetes.client.openapi.apis.CoreV1Api;
import io.kubernetes.client.util.Config;

import java.io.IOException;
import io.kubernetes.client.openapi.ApiException;

@Path("/hello")
public class GreetingResource {

    @GET
    @Produces(MediaType.TEXT_PLAIN)
    public String hello() throws IOException, ApiException {

        var api = new CoreV1Api(Config.fromCluster());
        var pods = api.listNamespacedPod("default").execute();

        for (var pod : pods.getItems()) {
            System.out.println(pod.getMetadata().getName());
        }
        return "World!";
    }
}
