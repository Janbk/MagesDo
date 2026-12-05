# Containerized Mages

This directory contains Docker configurations for building and running Mages in containers.

## Container Runtime Compatibility

All commands in this document work with both **Docker** and **Podman**.

### Using Podman

Podman is a daemonless container engine that can be used as a drop-in replacement for Docker in most cases.

#### Podman vs Docker Commands

| Docker Command | Podman Equivalent | Notes |
|---------------|-------------------|-------|
| `docker build` | `podman build` | Works the same |
| `docker run` | `podman run` | Works the same |
| `docker compose` | `podman compose` | Use Podman 4.0+ |
| `docker push` | `podman push` | Works the same |
| `docker pull` | `podman pull` | Works the same |

#### Running with Podman

For basic commands, just replace `docker` with `podman`:

```shell
# Build with Podman
podman build -t mages-desktop-builder -f containers/Dockerfile.desktop .

# Run with Podman
podman run --rm \
  -v $(pwd):/srv/app \
  -w /srv/app \
  mages-desktop-builder
```

#### Podman Compose

For Docker Compose files, use `podman compose` (available in Podman 4.0+):

```shell
# Build with Podman Compose
podman compose -f containers/docker-compose.desktop.yaml build

# Run with Podman Compose
podman compose -f containers/docker-compose.desktop.yaml run --rm builder

# Or start the full stack
podman compose -f containers/docker-compose.desktop.yaml up --build
```

#### Rootless Mode

Podman can run in rootless mode by default, which is more secure:

```shell
# No need for sudo or root privileges
podman build -t mages-desktop-builder -f containers/Dockerfile.desktop .
podman run --rm -v $(pwd):/srv/app -w /srv/app mages-desktop-builder
```

#### Podman System Service (Optional)

For better performance with rootless containers, you can enable the Podman socket:

```shell
# Start the Podman socket service (systemd)
systemctl --user enable --now podman.socket

# Now you can use podman without the daemon running
podman info
```

#### Storage Configuration

Podman uses different storage by default. For better performance with large builds:

```shell
# Configure storage (as root or with sudo)
sudo podman info  # Check current storage location
sudo mkdir -p /var/lib/containers/storage
```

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

### Podman-Specific Notes

When using Podman, keep in mind:

1. **Volume Mounts**: Podman handles volume mounts slightly differently. Use absolute paths:
   ```shell
   podman run --rm \
     -v $(pwd):/srv/app \
     -w /srv/app \
     mages-desktop-builder
   ```

2. **Build Cache**: Podman's build cache works the same as Docker's, so repeated builds will be faster.

3. **Resource Limits**: Use `--memory` flag for resource limits:
   ```shell
   podman run --rm --memory=8g \
     -v $(pwd):/srv/app \
     -w /srv/app \
     mages-desktop-builder
   ```

4. **Rootless Builds**: For large builds, you might need to increase the user namespace limits:
   ```shell
   # Check current limits
   cat /proc/sys/user/max_user_namespaces
   
   # Temporarily increase (as root)
   echo 28633 > /proc/sys/user/max_user_namespaces
   
   # Permanently increase (add to /etc/sysctl.conf)
   echo "user.max_user_namespaces=28633" | sudo tee -a /etc/sysctl.conf
   sudo sysctl -p
   ```

5. **SELinux**: On Fedora/RHEL/CentOS, you might need to add `:Z` to volume mounts:
   ```shell
   podman run --rm \
     -v $(pwd):/srv/app:Z \
     -w /srv/app \
     mages-desktop-builder
   ```
