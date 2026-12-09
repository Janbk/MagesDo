# 🏗️ Mages Full Development Environment

This guide sets up a **complete development environment** for Mages with:

- ✅ **Matrix Test Server** (Continuwuity) - Lightweight Matrix homeserver for testing
- ✅ **Mages Web Development Server** - Web-based Mages client with hot reload
- ✅ **Build Containers** - For building desktop and Android versions
- ✅ **Podman Support** - Works with both Podman and Docker

---

## 🚀 Quick Start

### 1. Start Everything

```bash
# Make setup script executable
chmod +x setup-dev-environment.sh

# Start all services
./setup-dev-environment.sh
```

### 2. Access Services

| Service | URL | Credentials |
|---------|-----|-------------|
| **Mages Web** | http://localhost:8080 | Username: `devuser`, Password: `devpass123` |
| **Matrix Server** | http://localhost:8008 | Homeserver for Mages |

### 3. Stop Everything

```bash
./setup-dev-environment.sh --down
```

### 4. Clean Up (Remove All)

```bash
./setup-dev-environment.sh --clean
```

---

## 📁 Files Created

| File | Purpose |
|------|---------|
| `docker-compose.dev-full.yaml` | Orchestrates all services |
| `continuwuity-config.toml` | Configuration for Matrix test server |
| `nginx.conf` | Optional proxy configuration |
| `setup-dev-environment.sh` | Setup/teardown script |

---

## 📋 Service Details

### 1. Matrix Test Server (Continuwuity)

- **Image:** `ghcr.io/continuwuity/continuwuity:latest`
- **Port:** `8008`
- **Volume:** `matrix-server-data` (persistent database)
- **Config:** `continuwuity-config.toml`
- **Registration Token:** `mages-dev-registration-token-123`

**Features:**
- Lightweight Matrix homeserver
- Perfect for testing
- Supports all Matrix APIs
- Fast startup

### 2. Mages Web Development Server

- **Build:** Uses `containers/Dockerfile`
- **Port:** `8080`
- **Volume:** Mounts source code for live reload
- **Environment:** Development mode with hot reload

**Features:**
- Hot reload on code changes
- Full Todo list functionality
- Connected to test Matrix server

### 3. Build Containers (Optional)

- **Desktop Build:** `build-desktop` service
- **Android Build:** `build-android` service
- **Usage:** Start with `--profile build`

```bash
# Start with build containers
podman compose -f docker-compose.dev-full.yaml --profile build up -d
```

### 4. Proxy (Optional)

- **Image:** `nginx:alpine`
- **Port:** `80`
- **Routes:**
  - `/_matrix/*` → Matrix server
  - `/*` → Mages Web
- **Usage:** Start with `--profile proxy`

```bash
# Start with proxy
podman compose -f docker-compose.dev-full.yaml --profile proxy up -d
# Then access at: http://localhost
```

---

## 🔧 Manual Commands

### Start Services

```bash
# Start all services
podman compose -f docker-compose.dev-full.yaml up -d

# Start with build containers
podman compose -f docker-compose.dev-full.yaml --profile build up -d

# Start with proxy
podman compose -f docker-compose.dev-full.yaml --profile proxy up -d

# Start everything
podman compose -f docker-compose.dev-full.yaml --profile build --profile proxy up -d
```

### Stop Services

```bash
# Stop all services
podman compose -f docker-compose.dev-full.yaml down

# Stop and remove volumes
podman compose -f docker-compose.dev-full.yaml down -v
```

### Rebuild

```bash
# Rebuild all images
podman compose -f docker-compose.dev-full.yaml build --no-cache

# Rebuild and restart
podman compose -f docker-compose.dev-full.yaml build --no-cache && \
  podman compose -f docker-compose.dev-full.yaml up -d --force-recreate
```

### View Logs

```bash
# View all logs
podman compose -f docker-compose.dev-full.yaml logs -f

# View Matrix server logs
podman compose -f docker-compose.dev-full.yaml logs -f matrix-server

# View Web app logs
podman compose -f docker-compose.dev-full.yaml logs -f web-dev
```

### Execute Commands in Containers

```bash
# Enter web-dev container
podman exec -it mages-web-dev /bin/sh

# Enter matrix-server container
podman exec -it mages-matrix-server /bin/sh

# Run Gradle command in web-dev
podman exec -it mages-web-dev ./gradlew :webApp:wasmJsBrowserDevelopmentRun
```

---

## 🧪 Testing Todo Lists

### 1. Create a Todo List

1. Open Mages Web at http://localhost:8080
2. Login with:
   - Username: `devuser`
   - Password: `devpass123`
   - Homeserver: `http://localhost:8008`
3. Click the **✓ Checklist** icon in the top bar
4. Click **Create New** or **Create First Todo List**

### 2. Add Todos

- Type a todo and press Enter or click Add
- Toggle completion with checkbox
- Edit by clicking on the todo text
- Delete with the trash icon

### 3. Test Sync

- Open multiple browser tabs
- Changes in one tab should sync to others in real-time
- Test offline mode by disabling network

### 4. Test Notifications

1. Go to **Settings** → **Notifications**
2. Enable **Todo lists** notifications
3. Have someone else (or another browser) modify a todo list
4. You should receive a notification

---

## 📊 Environment Variables

You can customize the environment by setting these variables before running the setup script:

```bash
# Set custom credentials
export MAGES_TEST_USER=myuser
export MAGES_TEST_PASSWORD=mypassword

# Then run setup
./setup-dev-environment.sh
```

---

## 🐳 Podman vs Docker

All commands work with both **Podman** and **Docker**:

| Action | Podman | Docker |
|--------|--------|--------|
| Start | `podman compose -f ... up -d` | `docker compose -f ... up -d` |
| Stop | `podman compose -f ... down` | `docker compose -f ... down` |
| Logs | `podman compose -f ... logs -f` | `docker compose -f ... logs -f` |
| Build | `podman compose -f ... build` | `docker compose -f ... build` |

**Note:** Podman 4.0+ is required for `podman compose` support.

---

## 🔄 Development Workflow

### 1. Make Code Changes

Edit files in your local repository:
- `shared/src/commonMain/kotlin/org/mlm/mages/todo/` - Todo logic
- `shared/src/commonMain/kotlin/org/mlm/mages/ui/screens/TodoListScreen.kt` - Todo UI
- `rust/src/todo.rs` - Rust todo implementation

### 2. Rebuild and Test

```bash
# Rebuild web app
podman compose -f docker-compose.dev-full.yaml build --no-cache web-dev
podman compose -f docker-compose.dev-full.yaml up -d --force-recreate web-dev

# Or rebuild everything
./setup-dev-environment.sh --clean
./setup-dev-environment.sh
```

### 3. Test Changes

- Refresh your browser
- Test the new functionality
- Check logs for errors

---

## 🎯 Common Tasks

### Build Desktop App

```bash
# Start build container
podman compose -f docker-compose.dev-full.yaml --profile build up -d build-desktop

# Build desktop app
podman exec -it mages-build-desktop ./gradlew :desktopApp:build
```

### Build Android APK

```bash
# Start build container
podman compose -f docker-compose.dev-full.yaml --profile build up -d build-android

# Build Android APK
podman exec -it mages-build-android ./gradlew :androidApp:assembleRelease
```

### Run Tests

```bash
# Run Kotlin tests
podman exec -it mages-web-dev ./gradlew test

# Run specific test
podman exec -it mages-web-dev ./gradlew :shared:test --tests "org.mlm.mages.todo.*"
```

---

## 🛠️ Troubleshooting

### Matrix Server Not Starting

```bash
# Check logs
podman logs mages-matrix-server

# Check if port is available
podman ps
netstat -tuln | grep 8008
```

### Web App Not Starting

```bash
# Check build logs
podman compose -f docker-compose.dev-full.yaml logs -f web-dev

# Check if port is available
netstat -tuln | grep 8080
```

### Registration Failing

```bash
# Check if server is ready
curl http://localhost:8008/_matrix/key/v2/server

# Try manual registration
curl -X POST http://localhost:8008/_matrix/client/v3/register \
  -H 'Content-Type: application/json' \
  -d '{"username":"testuser","password":"testpass","auth":{"type":"m.login.registration_token","token":"mages-dev-registration-token-123"}}'
```

### Port Conflicts

```bash
# Find and kill process on port
lsof -ti:8008 | xargs kill -9
lsof -ti:8080 | xargs kill -9
```

### Clean Slate

```bash
# Remove all containers, volumes, and images
podman system prune -a -f --volumes

# Then restart
./setup-dev-environment.sh
```

---

## 📚 Additional Resources

- **Continuwuity:** https://github.com/continuwuity/continuwuity
- **Matrix Spec:** https://spec.matrix.org/
- **Mages README:** README.md
- **Container Docs:** containers/ReadMe.md

---

## 🎉 All Set!

You now have a **complete development environment** for Mages with:

- ✅ Matrix test server for isolated testing
- ✅ Web development server with hot reload
- ✅ Build containers for all platforms
- ✅ Easy setup and teardown

**Happy developing!** 🚀

## 🧪 Running Tests with Playwright

Mages now includes **Playwright** for end-to-end testing of the Todo list functionality.

### Test Files Created

| File | Purpose |
|------|---------|
| `package.json` | Node.js dependencies for Playwright |
| `playwright.config.ts` | Playwright test configuration |
| `e2e/todo.spec.ts` | Todo list end-to-end tests |
| `.env.example` | Environment variable template |

### Running Tests

**Option 1: Using Setup Script**
```bash
# Start services and run tests automatically
./setup-dev-environment.sh --test
```

**Option 2: Manual Test Execution**
```bash
# Install dependencies
npm install

# Install browsers
npx playwright install chromium firefox webkit

# Run all tests
npm run test

# Run only Todo tests
npm run test:todo

# Run tests with UI
npm run test:ui

# Run tests in headed mode (visible browser)
npm run test:headed
```

**Option 3: Using Docker Compose**
```bash
# Start services with test profile
podman compose -f docker-compose.dev-full.yaml --profile test up
```

### Test Configuration

The `playwright.config.ts` is configured for:
- **Chromium, Firefox, WebKit** - All major browsers
- **Parallel execution** - Faster test runs
- **Screenshots on failure** - Automatic debugging
- **Video recording** - For debugging
- **Trace viewer** - Detailed test execution traces
- **Container-friendly** - Works in Docker/Podman

### Test Cases Included

The `e2e/todo.spec.ts` includes tests for:
- Login/logout functionality
- Todo list navigation
- Creating new todo lists
- Adding todo items
- Marking todos as complete
- Deleting todo items
- Sync status indicator
- Manual refresh button
- Error handling (invalid login)
- Notifications settings

### Environment Variables

You can customize the test environment:

```bash
# Set custom test user
export TEST_USERNAME=myuser
export TEST_PASSWORD=mypassword

# Set custom Matrix server
export MATRIX_SERVER=http://localhost:8008

# Set custom web URL
export PLAYWRIGHT_BASE_URL=http://localhost:8080
```

Or use the `.env.example` file as a template.

### Viewing Test Results

After running tests, you can view the results:

```bash
# Open HTML report
npx playwright show-report

# Open trace viewer for a specific test
npx playwright show-trace test-results/todo-should-add-a-new-todo-item/trace.zip
```

### Writing New Tests

To add new tests:

1. Create a new file in `e2e/` (e.g., `e2e/new-feature.spec.ts`)
2. Use the existing `todo.spec.ts` as a template
3. Run tests to verify

---

**You now have a complete development environment for Mages with Playwright end-to-end testing!**
