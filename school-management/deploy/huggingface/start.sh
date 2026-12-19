#!/bin/bash
# The backend is a single Spring Boot application now (it used to start the registry, six services and the gateway).
# PORT is what the host maps to the container (Space / Railway / `docker run -e PORT=...`).
export SERVER_PORT=${PORT:-7860}
exec java -jar /app/app.jar
