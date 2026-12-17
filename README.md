# EscapeHub26
1.OVERVIEW
    Escapehub is a springboot application for a solo/coop web based puzzle game



2.Prerequisites

Docker desktop

Docker Compose v2

Access to the published image in GitHub Container Registry(GHCR)

Local development
-Jdk17

-Maven

-an IDE such as IntelliJ IDEA,Visual studio ,etc

3.Docker configuration
3.1Docker IMAGE_TAG
The default IMAGE_TAG:-v1.0.0

To start the application open the terminal in the directory containing docker-compose.yml and execute:

docker compose down -v

docker compose pull

docker compose up

for different version configuration change the version.env to a valid version featured on the GHCR

docker compose --env-file version.env pull
docker compose --env-file version.env up -d

3.4 Verify application health

Open:

http://localhost:8080/actuator/health
3.4 Verify application health

Open:

http://localhost:8080/actuator/health

Or use:

curl http://localhost:8080/actuator/health

Expected response:

{
"groups": ["liveness", "readiness"],
"status": "UP"
}

A status of UP indicates that the application is healthy.

Stop the application

docker compos
e --env-file version.env down

To remove containers and database volumes and start with a clean database:

docker compose --env-file version.env down -v

Warning: The -v option deletes persistent database data. Use it only when a fresh database is required.


4.Troubleshooting

4.1-GHCR image cannot be pulled

If Docker reports denied or not found:

Verify the image package name.

Verify that the requested version tag exists in GitHub Packages.

If the package is private, authenticate with a GitHub account that has access and a token with the required package-read permissions.

For example:

docker login ghcr.io

Then retry:

docker compose --env-file version.env pull

4.2-Backend container is not running

Check container status:

docker compose --env-file version.env ps -a

Check backend logs:

docker compose --env-file version.env logs escapehub26 --tail 100

Look for application startup errors, database connection failures or configuration problems.

4.3-GHCR image cannot be pulled

If Docker reports denied or not found:

Verify the image package name.

Verify that the requested version tag exists in GitHub Packages.

If the package is private, authenticate with a GitHub account that has access and a token with the required package-read permissions.

For example:

docker login ghcr.io

Then retry:

docker compose --env-file version.env pull
