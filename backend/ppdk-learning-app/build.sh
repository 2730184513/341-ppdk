#!/bin/sh
set -eu
SCRIPT_DIR=$(CDPATH= cd -- "$(dirname -- "$0")" && pwd)
PROJECT_DIR=$(dirname -- "$SCRIPT_DIR")
DEFAULT_IMAGE=$(cat "$SCRIPT_DIR/.image-name")
IMAGE_NAME=${IMAGE_NAME:-$DEFAULT_IMAGE}
if [ "${SKIP_MAVEN_BUILD:-false}" != "true" ]; then
    (cd "$PROJECT_DIR" && mvn -B verify "$@")
fi
if [ ! -f "$SCRIPT_DIR/target/app.jar" ]; then
    echo "Missing target/app.jar; run mvn verify first." >&2
    exit 1
fi
docker build --tag "$IMAGE_NAME" --file "$SCRIPT_DIR/Dockerfile" "$SCRIPT_DIR"
# Multi-platform publishing (choose a registry image name):
# docker buildx build --platform linux/amd64,linux/arm64 --tag "$IMAGE_NAME" --push "$SCRIPT_DIR"
