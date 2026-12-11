package org.acme.rbac.http;

import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.ForbiddenException;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.NotFoundException;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.Context;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.core.UriInfo;

import org.acme.rbac.domain.Environment;
import org.acme.rbac.domain.EnvironmentStatus;
import org.acme.rbac.service.EnvironmentService;


@Path("/rbac/environments")
public class EnvironmentResource {
    private static final String DEVELOPMENT_USER_ID = "dev-user";

    private final EnvironmentService environments;

    public EnvironmentResource(EnvironmentService environments) {
        this.environments = environments;
    }

    @POST
    @Produces(MediaType.APPLICATION_JSON)
    public Response create(@Context UriInfo uriInfo) {
        EnvironmentService.CreateResult result = environments.create(DEVELOPMENT_USER_ID);
        EnvironmentResponse response = EnvironmentResponse.from(result.environment());
        if (result.created()) {
            return Response.created(uriInfo.getAbsolutePathBuilder().path(DEVELOPMENT_USER_ID).build())
                    .entity(response).build();
        }
        return Response.ok(response).build();
    }

    @GET
    @Path("/{userId}")
    @Produces(MediaType.APPLICATION_JSON)
    public EnvironmentResponse get(@PathParam("userId") String userId) {
        requireCurrentUser(userId);
        return environments.get(userId).map(EnvironmentResponse::from).orElseThrow(NotFoundException::new);
    }

    @DELETE
    @Path("/{userId}")
    public Response delete(@PathParam("userId") String userId) {
        requireCurrentUser(userId);
        return environments.delete(userId) ? Response.accepted().build() : Response.noContent().build();
    }

    private static void requireCurrentUser(String userId) {
        if (!DEVELOPMENT_USER_ID.equals(userId)) {
            throw new ForbiddenException();
        }
    }

    public record EnvironmentResponse(String userId, String namespace, EnvironmentStatus status) {
        private static EnvironmentResponse from(Environment environment) {
            return new EnvironmentResponse(environment.userId(), environment.namespaceName(), environment.status());
        }
    }
}
