# Containerized Mages

This directory contains Docker configurations for building and running Mages in containers.

## Mages Web

### Usage

[`compose.override.template.yaml`](./compose.override.template.yaml) should be
copied to `compose.override.yaml`, adjusted if needed, then:

```shell
docker compose up --detach
```

Then Mages Web should be available at <http://127.0.0.1:8080> (with default
template values).

### Prebuilt image

Tagged releases publish `ghcr.io/mlm-games/mages-web` for `linux/amd64` and
`linux/arm64`:

```shell
docker run --rm --detach --name mages \
  --publish 127.0.0.1:8080:8080 \
  ghcr.io/mlm-games/mages-web:latest
```

`docker compose pull` fetches the published image for the compose setup instead
of building it locally.

NOTE: this setup is not ready to be deployed publicly. If that is needed, the
container should be served with a reverse proxy and TLS.

## Mages Linux Desktop

### Building the Desktop App

To build the Linux desktop application (AppImage, .deb, .rpm) using Docker:

```shell
# Build the container
docker build -t mages-desktop-builder -f containers/Dockerfile.desktop .

# Run the build (artifacts will be in ./desktopApp/build/compose/binaries/main)
docker run --rm \
  -v $(pwd):/srv/app \
  -w /srv/app \
  mages-desktop-builder
```

Or using Docker Compose:

```shell
# Build and run
docker compose -f containers/docker-compose.desktop.yaml build
docker compose -f containers/docker-compose.desktop.yaml run --rm builder
```

### Using Docker Compose with Server

To build and serve the built packages:

```shell
# Start the build and server
docker compose -f containers/docker-compose.desktop.yaml up --build

# Access built packages at http://localhost:8080
```

### Build Output

The build process creates the following packages in `desktopApp/build/compose/binaries/main/`:
- `Mages-*.AppImage` - Portable AppImage for Linux
- `Mages-*.deb` - Debian package
- `Mages-*.rpm` - RPM package for Fedora/RHEL

### Requirements

- Docker 20.10+
- At least 8GB of RAM (recommended for full build)
- Disk space: ~10GB for dependencies and build cache

### Customization

You can customize the build by setting environment variables:

```shell
docker build \
  --build-arg jdk_version=25 \
  -t mages-desktop-builder \
  -f containers/Dockerfile.desktop .
```

### Notes

- The build uses JDK 25 (JetBrains Runtime SDK 25) as required by the desktop app
- Rust toolchain version is specified in `rust-toolchain.toml`
- Build artifacts are cached between runs for faster rebuilds
- The container includes all necessary dependencies for building native packages
