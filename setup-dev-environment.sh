#!/bin/bash

# Mages Full Development Environment Setup Script
# Sets up: Matrix test server + Mages Web + Build containers + Playwright Tests
#
# Usage:
#   ./setup-dev-environment.sh        # Start all services
#   ./setup-dev-environment.sh --down # Stop all services
#   ./setup-dev-environment.sh --clean # Stop and remove all services + volumes
#   ./setup-dev-environment.sh --test # Start services and run Playwright tests

set -e

# Configuration
COMPOSE_FILE="docker-compose.dev-full.yaml"
MATRIX_SERVER="http://localhost:8008"
MAGES_WEB="http://localhost:8080"
TEST_USER="${MAGES_TEST_USER:-devuser}"
TEST_PASSWORD="${MAGES_TEST_PASSWORD:-devpass123}"
REGISTRATION_TOKEN="mages-dev-registration-token-123"

# Colors
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Functions
print_header() {
    echo -e "${BLUE}=== $1 ===${NC}"
}

print_success() {
    echo -e "${GREEN}\u2713 $1${NC}"
}

print_warning() {
    echo -e "${YELLOW}\u26a0 $1${NC}"
}

print_error() {
    echo -e "${RED}\u2717 $1${NC}"
}

print_info() {
    echo -e "${BLUE}\u2139 $1${NC}"
}

# Function to run Playwright tests
run_tests() {
    print_header "Running Playwright Tests"
    
    # Wait for services to be ready
    print_info "Waiting for services to be ready..."
    for i in $(seq 1 30); do
        if curl -sf "$MATRIX_SERVER/_matrix/key/v2/server" > /dev/null 2>&1 && \
           curl -sf "$MAGES_WEB" > /dev/null 2>&1; then
            print_success "Services are ready!"
            break
        fi
        if [ $((i % 5)) -eq 0 ]; then
            echo "   Still waiting... ($i/30)"
        fi
        sleep 2
    done
    
    # Run tests in a container
    print_info "Running Playwright tests..."
    podman run --rm \
        --name mages-test-runner \
        -v $(pwd):/srv/app:Z \
        -w /srv/app \
        -e MATRIX_SERVER=$MATRIX_SERVER \
        -e TEST_USERNAME=$TEST_USER \
        -e TEST_PASSWORD=$TEST_PASSWORD \
        -e MATRIX_REGISTRATION_TOKEN=$REGISTRATION_TOKEN \
        -e TEST_HOMESERVER=$MATRIX_SERVER \
        -e PLAYWRIGHT_BASE_URL=$MAGES_WEB \
        --network mages-dev-network \
        node:20-alpine \
        sh -c "npm install && npx playwright install chromium && npm run test"
    
    print_success "Tests completed!"
}

# Parse arguments
ACTION="up"
for arg in "$@"; do
    case "$arg" in
        --down|down)
            ACTION="down"
            ;;
        --clean|clean)
            ACTION="clean"
            ;;
        --test|test)
            ACTION="test"
            ;;
        --help|-h)
            echo "Usage: $0 [--down|--clean|--test]"
            echo "  --up (default): Start all services"
            echo "  --down: Stop all services"
            echo "  --clean: Stop and remove all services + volumes"
            echo "  --test: Start services and run Playwright tests"
            exit 0
            ;;
        *)
            echo "Unknown option: $arg"
            exit 1
            ;;
    esac
done

# Main
case "$ACTION" in
    "down")
        print_header "Stopping Development Environment"
        
        # Stop all containers
        if podman compose -f "$COMPOSE_FILE" ps -q | grep -q .; then
            print_info "Stopping containers..."
            podman compose -f "$COMPOSE_FILE" down
            print_success "Containers stopped"
        else
            print_warning "No containers running"
        fi
        
        print_success "Development environment stopped"
        ;;
    
    "clean")
        print_header "Cleaning Development Environment"
        
        # Stop and remove containers
        if podman compose -f "$COMPOSE_FILE" ps -aq | grep -q .; then
            print_info "Removing containers..."
            podman compose -f "$COMPOSE_FILE" down -v
            print_success "Containers removed"
        else
            print_warning "No containers to remove"
        fi
        
        # Remove volumes
        if podman volume ls -q | grep -q "mages\|continuwuity"; then
            print_info "Removing volumes..."
            podman volume prune -f --filter "name=mages\|continuwuity"
            print_success "Volumes removed"
        else
            print_warning "No volumes to remove"
        fi
        
        print_success "Development environment cleaned"
        ;;
    
    "test")
        print_header "Starting Services and Running Tests"
        
        # Check if Podman is available
        if ! command -v podman &> /dev/null; then
            print_error "Podman is not installed"
            echo "Install Podman first: https://podman.io/getting-started/installation"
            exit 1
        fi
        
        # Check if compose file exists
        if [ ! -f "$COMPOSE_FILE" ]; then
            print_error "Compose file not found: $COMPOSE_FILE"
            echo "Run this script from the MagesDo repository root"
            exit 1
        fi
        
        # Check if config file exists
        if [ ! -f "continuwuity-config.toml" ]; then
            print_info "Creating Continuwuity config..."
            cat > continuwuity-config.toml <<EOF
[global]
server_name = "localhost"
address = "0.0.0.0"
port = 8008
database_path = "/data/continuwuity.db"
allow_registration = true
registration_token = "$REGISTRATION_TOKEN"
log = "info"
EOF
            print_success "Config created"
        fi
        
        # Start services
        print_info "Starting containers..."
        podman compose -f "$COMPOSE_FILE" up -d
        
        # Register test user
        print_info "Registering test user..."
        STATUS=$(curl -s -o /dev/null -w '%{http_code}' \
            -X POST "$MATRIX_SERVER/_matrix/client/v3/register" \
            -H 'Content-Type: application/json' \
            -d "{\"username\":\"$TEST_USER\",\"password\":\"$TEST_PASSWORD\",\"auth\":{\"type\":\"m.login.registration_token\",\"token\":\"$REGISTRATION_TOKEN\"}}")
        
        if [ "$STATUS" = "200" ]; then
            print_success "Test user registered successfully"
        elif [ "$STATUS" = "400" ]; then
            # Try with bootstrap token
            print_info "Trying with bootstrap token..."
            BOOTSTRAP_TOKEN=$(podman logs mages-matrix-server 2>&1 | grep -o 'using the registration token [^ ]*' | awk '{print $NF}' | tail -n 1 || true)
            if [ -n "$BOOTSTRAP_TOKEN" ]; then
                STATUS=$(curl -s -o /dev/null -w '%{http_code}' \
                    -X POST "$MATRIX_SERVER/_matrix/client/v3/register" \
                    -H 'Content-Type: application/json' \
                    -d "{\"username\":\"$TEST_USER\",\"password\":\"$TEST_PASSWORD\",\"auth\":{\"type\":\"m.login.registration_token\",\"token\":\"$BOOTSTRAP_TOKEN\"}}")
                if [ "$STATUS" = "200" ]; then
                    print_success "Test user registered (bootstrap token)"
                else
                    print_warning "Could not register user (HTTP $STATUS)"
                fi
            else
                print_warning "Could not get bootstrap token"
            fi
        else
            print_warning "Registration returned HTTP $STATUS"
        fi
        
        # Run tests
        run_tests
        
        # Print access information
        echo ""
        print_header "Development Environment Ready!"
        echo ""
        echo "\ud83c\udf10 Services:"
        echo "   Mages Web:     $MAGES_WEB"
        echo "   Matrix Server: $MATRIX_SERVER"
        echo ""
        echo "\ud83d\udc64 Login Credentials:"
        echo "   Username: $TEST_USER"
        echo "   Password: $TEST_PASSWORD"
        echo "   Homeserver: $MATRIX_SERVER"
        echo ""
        echo "\ud83d\udcdd Commands:"
        echo "   View logs:     podman compose -f $COMPOSE_FILE logs -f"
        echo "   Stop:          podman compose -f $COMPOSE_FILE down"
        echo "   Rebuild:       podman compose -f $COMPOSE_FILE build --no-cache && podman compose -f $COMPOSE_FILE up -d --force-recreate"
        echo "   Clean:         ./setup-dev-environment.sh --clean"
        echo "   Run tests:     ./setup-dev-environment.sh --test"
        echo ""
        print_success "Happy developing! \ud83d\ude80"
        ;;
    
    "up")
        print_header "Starting Development Environment"
        
        # Check if Podman is available
        if ! command -v podman &> /dev/null; then
            print_error "Podman is not installed"
            echo "Install Podman first: https://podman.io/getting-started/installation"
            exit 1
        fi
        
        # Check if compose file exists
        if [ ! -f "$COMPOSE_FILE" ]; then
            print_error "Compose file not found: $COMPOSE_FILE"
            echo "Run this script from the MagesDo repository root"
            exit 1
        fi
        
        # Check if config file exists
        if [ ! -f "continuwuity-config.toml" ]; then
            print_info "Creating Continuwuity config..."
            cat > continuwuity-config.toml <<EOF
[global]
server_name = "localhost"
address = "0.0.0.0"
port = 8008
database_path = "/data/continuwuity.db"
allow_registration = true
registration_token = "$REGISTRATION_TOKEN"
log = "info"
EOF
            print_success "Config created"
        fi
        
        # Start services
        print_info "Starting containers..."
        podman compose -f "$COMPOSE_FILE" up -d
        
        # Wait for Matrix server to be ready
        print_info "Waiting for Matrix server to start..."
        for i in $(seq 1 30); do
            if curl -sf "$MATRIX_SERVER/_matrix/key/v2/server" > /dev/null 2>&1; then
                print_success "Matrix server is ready!"
                break
            fi
            if [ $((i % 5)) -eq 0 ]; then
                echo "   Still waiting... ($i/30)"
            fi
            sleep 2
        done
        
        if ! curl -sf "$MATRIX_SERVER/_matrix/key/v2/server" > /dev/null 2>&1; then
            print_error "Matrix server failed to start"
            print_info "Check logs with: podman compose -f $COMPOSE_FILE logs matrix-server"
            exit 1
        fi
        
        # Register test user
        print_info "Registering test user..."
        STATUS=$(curl -s -o /dev/null -w '%{http_code}' \
            -X POST "$MATRIX_SERVER/_matrix/client/v3/register" \
            -H 'Content-Type: application/json' \
            -d "{\"username\":\"$TEST_USER\",\"password\":\"$TEST_PASSWORD\",\"auth\":{\"type\":\"m.login.registration_token\",\"token\":\"$REGISTRATION_TOKEN\"}}")
        
        if [ "$STATUS" = "200" ]; then
            print_success "Test user registered successfully"
        elif [ "$STATUS" = "400" ]; then
            # Try with bootstrap token
            print_info "Trying with bootstrap token..."
            BOOTSTRAP_TOKEN=$(podman logs mages-matrix-server 2>&1 | grep -o 'using the registration token [^ ]*' | awk '{print $NF}' | tail -n 1 || true)
            if [ -n "$BOOTSTRAP_TOKEN" ]; then
                STATUS=$(curl -s -o /dev/null -w '%{http_code}' \
                    -X POST "$MATRIX_SERVER/_matrix/client/v3/register" \
                    -H 'Content-Type: application/json' \
                    -d "{\"username\":\"$TEST_USER\",\"password\":\"$TEST_PASSWORD\",\"auth\":{\"type\":\"m.login.registration_token\",\"token\":\"$BOOTSTRAP_TOKEN\"}}")
                if [ "$STATUS" = "200" ]; then
                    print_success "Test user registered (bootstrap token)"
                else
                    print_warning "Could not register user (HTTP $STATUS)"
                fi
            else
                print_warning "Could not get bootstrap token"
            fi
        else
            print_warning "Registration returned HTTP $STATUS"
        fi
        
        # Wait for Web app to be ready
        print_info "Waiting for Mages Web to start..."
        for i in $(seq 1 30); do
            if curl -sf "$MAGES_WEB" > /dev/null 2>&1; then
                print_success "Mages Web is ready!"
                break
            fi
            if [ $((i % 5)) -eq 0 ]; then
                echo "   Still waiting... ($i/30)"
            fi
            sleep 2
        done
        
        if ! curl -sf "$MAGES_WEB" > /dev/null 2>&1; then
            print_warning "Mages Web may still be building (this can take several minutes)"
            print_info "Check build progress with: podman compose -f $COMPOSE_FILE logs web-dev"
        fi
        
        # Print access information
        echo ""
        print_header "Development Environment Ready!"
        echo ""
        echo "\ud83c\udf10 Services:"
        echo "   Mages Web:     $MAGES_WEB"
        echo "   Matrix Server: $MATRIX_SERVER"
        echo ""
        echo "\ud83d\udc64 Login Credentials:"
        echo "   Username: $TEST_USER"
        echo "   Password: $TEST_PASSWORD"
        echo "   Homeserver: $MATRIX_SERVER"
        echo ""
        echo "\ud83d\udcdd Commands:"
        echo "   View logs:     podman compose -f $COMPOSE_FILE logs -f"
        echo "   Stop:          podman compose -f $COMPOSE_FILE down"
        echo "   Rebuild:       podman compose -f $COMPOSE_FILE build --no-cache && podman compose -f $COMPOSE_FILE up -d --force-recreate"
        echo "   Clean:         ./setup-dev-environment.sh --clean"
        echo "   Run tests:     ./setup-dev-environment.sh --test"
        echo ""
        print_success "Happy developing! \ud83d\ude80"
        ;;
esac
