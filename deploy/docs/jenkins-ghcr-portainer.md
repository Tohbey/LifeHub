# Deploy LifeHub to the homelab

Jenkins builds the Maven reactor, runs the existing test stages, and publishes nine images to GHCR on the `main` branch. Portainer runs the images using `deploy/docker-compose.portainer.yml`. Each release uses the same `sha-<12 character commit>` tag across all images.

## Prepare the homelab

The Docker host needs the existing shared network (default `homelab`), MySQL, Kafka and Logto. LifeHub joins that network. Complete the one-time database and Kafka preparation described in [the deployment guide](../../README.md#15-deployment-with-docker-compose). The stack expects the private CA file on the Docker host at the path specified by `LOGTO_CA_HOST_PATH`.

## Jenkins

1. Create a multibranch pipeline for this repository and set the script path to `deploy/Jenkinsfile`.
2. Use an agent with JDK 21, Docker, Maven wrapper prerequisites and Chromium's system libraries for Playwright. The pipeline downloads Chromium as the Jenkins user. The integration tests use Docker.
3. The agent's Docker client must have access to publish to the selected GHCR namespace. Set the Jenkins parameter `GHCR_NAMESPACE` to the lowercase GitHub user or organization name.
4. Run the `main` build. Its description shows the image tag after all pushes finish. Other branches run the build stages without publishing.

## Portainer

1. Create a stack on the homelab Docker environment using the repository and `deploy/docker-compose.portainer.yml`, or paste that file into the stack editor.
2. Use `deploy/portainer.env.example` as the starting point for stack environment variables. Replace the example URLs, namespace, image tag, CA path and service values. Supply each service's database and migration values and the machine-to-machine values where listed. The template contains no real secrets.
3. Ensure the Portainer environment can pull the GHCR images, then deploy the stack. The existing reverse proxy can forward to `lifehub-app:8089` on the shared network.

For a release, set `LIFEHUB_VERSION` to the tag shown by the successful Jenkins build and update the stack with image pulling enabled. Check container health in Portainer. To roll back, select the previous tag and update the stack again; database migrations are not reversed by changing image tags.

This stack targets Docker Compose on a Portainer Docker environment. The original `deploy/docker-compose.lifehub.yml` remains available for local image builds. Portainer deployment is a separate step after Jenkins publishes the images.
