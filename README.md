# VMaaS development

VMaaS runs in Quarkus dev mode on the k3s cluster. Skaffold builds and pushes
the dev image, deploys it, forwards the app to your machine, and syncs local
source edits into the running Pod.

## Prerequisites

- Docker running locally, with push access to `ghcr.io/jyvers/vmaas/quarkus-app`.
- `kubectl` and Skaffold installed.
- Access to the k3s cluster through `$HOME/.kube/config`.
- A `ghcr-pull` image pull Secret in the `default` namespace. The Deployment
  uses it to pull the image from GHCR. This is separate from the local Docker
  login used to push the image.

## Start the dev environment

From the repository root, log in to GHCR if needed:

```bash
docker login ghcr.io
```

Then run:

```bash
skaffold dev \
  --kubeconfig="$HOME/.kube/config" \
  --namespace default \
  --default-repo ghcr.io/jyvers/vmaas \
  --tag remote-dev \
  --port-forward=services
```

Keep Skaffold running in that terminal. When the logs show
`Profile dev activated. Live Coding activated`, open
[http://localhost:8080/hello](http://localhost:8080/hello).
If Skaffold picks a different local port, use the port printed in its output.

## Edit and reload

Skaffold syncs files under `src/` into `/workspace/src/` in the container.
Quarkus recompiles and reloads the app there. You don't need to run Maven on
your host or push a new image for each Java edit. Changes to `pom.xml` or
`src/main/docker/Dockerfile.dev` trigger an image rebuild instead.

Press `Ctrl+C` to stop the session. By default, Skaffold removes the Kubernetes
resources it deployed for the session.