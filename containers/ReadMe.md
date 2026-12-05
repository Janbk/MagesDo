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

## Mages Android APK

### Building Android APK with Containers

Yes, you can build Android APKs with Podman! The container includes:
- Java 21 (required for Android builds)
- Android SDK with platforms, build-tools, and NDK
- Rust toolchain with Android targets
- cargo-ndk for building Rust code for Android
- Gradle for building the APK

### Build with Docker/Podman

```shell
# Build the container (this will download Android SDK, NDK, etc.)
docker build -t mages-android-builder -f containers/Dockerfile.android .

# Run the build (creates debug APK - no signing required)
docker run --rm \
  -v $(pwd):/srv/app \
  -w /srv/app \
  mages-android-builder

# APK will be in: androidApp/build/outputs/apk/debug/mages-debug.apk
```

### Build with Docker Compose

```shell
# Build and run
docker compose -f containers/docker-compose.android.yaml build
docker compose -f containers/docker-compose.android.yaml run --rm builder

# Access built APKs in: androidApp/build/outputs/apk/debug/
```

### Build with Podman

```shell
# Build the container
podman build -t mages-android-builder -f containers/Dockerfile.android .

# Run the build
podman run --rm \
  -v $(pwd):/srv/app \
  -w /srv/app \
  mages-android-builder
```

### Build with Podman Compose

```shell
# Build and run
podman compose -f containers/docker-compose.android.yaml build
podman compose -f containers/docker-compose.android.yaml run --rm builder
```

### Build Output

The build creates the following files:
- `androidApp/build/outputs/apk/debug/mages-debug.apk` - Debug APK (unsigned)
- Universal APK (if splits are enabled)
- Per-ABI APKs (arm64-v8a, armeabi-v7a, x86_64, x86)

### Release Builds (Signed APKs)

For release builds, you need a signing keystore. You can:

1. **Mount your keystore file**:
   ```shell
   docker run --rm \
     -v $(pwd):/srv/app \
     -v /path/to/your.keystore:/srv/app/release.keystore:ro \
     -w /srv/app \
     -e KEYSTORE_PATH=/srv/app/release.keystore \
     -e STORE_PASSWORD=yourpassword \
     -e KEY_ALIAS=youralias \
     -e KEY_PASSWORD=yourkeypassword \
     mages-android-builder-release
   ```

2. **Use Docker Compose with environment variables**:
   ```yaml
   # In docker-compose.override.yaml
   services:
     release-builder:
       build:
         context: .
         dockerfile: containers/Dockerfile.android
       volumes:
         - .:/srv/app
         - ./release.keystore:/srv/app/release.keystore:ro
       environment:
         - KEYSTORE_PATH=/srv/app/release.keystore
         - STORE_PASSWORD=${STORE_PASSWORD}
         - KEY_ALIAS=${KEY_ALIAS}
         - KEY_PASSWORD=${KEY_PASSWORD}
       command: ./gradlew :androidApp:assembleRelease --no-daemon
   ```

### Requirements

- **Docker/Podman**: 20.10+
- **RAM**: 12GB+ recommended (Android SDK + NDK + build cache)
- **Disk Space**: 20GB+ (Android SDK alone is ~10GB)
- **Build Time**: 30-60 minutes for first build, faster for subsequent builds

### Podman-Specific Notes for Android

1. **User Namespaces**: Android builds require many user namespaces. On Fedora/RHEL:
   ```shell
   # Increase user namespace limit
   echo "user.max_user_namespaces=28633" | sudo tee -a /etc/sysctl.conf
   sudo sysctl -p
   ```

2. **SELinux**: On Fedora/RHEL/CentOS, add `:Z` to volume mounts:
   ```shell
   podman run --rm \
     -v $(pwd):/srv/app:Z \
     -w /srv/app \
     mages-android-builder
   ```

3. **KVM**: If you want to run Android emulators in the container, you need to pass through KVM:
   ```shell
   podman run --rm \
     --device /dev/kvm \
     -v $(pwd):/srv/app \
     -w /srv/app \
     mages-android-builder
   ```

4. **USB Devices**: To connect to physical Android devices for testing:
   ```shell
   # Find your device
   lsusb
   
   # Pass through USB device (replace with your device IDs)
   podman run --rm \
     --device /dev/bus/usb/001/002 \
     -v $(pwd):/srv/app \
     -w /srv/app \
     mages-android-builder
   ```

### Customization

You can customize the Android build by setting build arguments:

```shell
docker build \
  --build-arg ANDROID_API=34 \
  --build-arg ANDROID_BUILD_TOOLS=34.0.0 \
  --build-arg ANDROID_NDK_VERSION=26.2.11394342 \
  --build-arg CARGO_NDK_VERSION=4.0.0 \
  -t mages-android-builder \
  -f containers/Dockerfile.android .
```

### Troubleshooting

1. **Out of Memory**: Increase Docker/Podman memory limit to at least 12GB
2. **Build Cache**: First build takes a while. Subsequent builds are much faster
3. **Android Licenses**: If you see license acceptance prompts, run:
   ```shell
   yes | sdkmanager --licenses
   ```
4. **NDK Download**: NDK download can take a while depending on your internet connection

### Performance Tips

1. **Use Build Cache**: The Dockerfile uses `--mount=type=cache` for Gradle and Cargo caches
2. **Volume Mounts**: Mounting the project directory allows for faster iterative builds
3. **Multi-stage Build**: The final image is small, only containing the built APK
4. **Parallel Builds**: Gradle will automatically use parallel builds

### Alternative: Use GitHub Actions

For CI/CD builds, consider using GitHub Actions with the existing workflow:
- [`.github/workflows/release-android.yml`](../.github/workflows/release-android.yml)
- This workflow handles signing, version bumping, and release creation

### Summary

| Task | Docker Command | Podman Command |
|------|---------------|---------------|
| Build container | `docker build -t mages-android-builder -f containers/Dockerfile.android .` | `podman build -t mages-android-builder -f containers/Dockerfile.android .` |
| Build APK | `docker run --rm -v $(pwd):/srv/app -w /srv/app mages-android-builder` | `podman run --rm -v $(pwd):/srv/app -w /srv/app mages-android-builder` |
| Compose build | `docker compose -f containers/docker-compose.android.yaml build` | `podman compose -f containers/docker-compose.android.yaml build` |
| Compose run | `docker compose -f containers/docker-compose.android.yaml run --rm builder` | `podman compose -f containers/docker-compose.android.yaml run --rm builder` |

**Yes, you can absolutely build APKs with Podman!** 🎉
