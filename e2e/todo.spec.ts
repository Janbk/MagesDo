import { test, expect } from '@playwright/test';
import * as fs from 'fs';
import * as path from 'path';
import { execSync } from 'child_process';

// Configuration for Continuwuity test server
const MATRIX_SERVER = process.env.MATRIX_SERVER || 'http://localhost:8008';
const TEST_USER = process.env.TEST_USERNAME || 'devuser';
const TEST_PASSWORD = process.env.TEST_PASSWORD || 'devpass123';
const TEST_HOMESERVER = process.env.TEST_HOMESERVER || 'http://localhost:8008';

// Must match `registration_token` in continuwuity-config.toml
function getRegistrationToken(): string {
  if (process.env.MATRIX_REGISTRATION_TOKEN) return process.env.MATRIX_REGISTRATION_TOKEN;
  try {
    const cfg = fs.readFileSync(path.resolve(__dirname, '..', 'continuwuity-config.toml'), 'utf8');
    const m = cfg.match(/registration_token\s*=\s*"([^"]+)"/);
    if (m) return m[1];
  } catch { /* fall back to default below */ }
  return 'mages-dev-registration-token-123';
}

async function registerWithToken(token: string): Promise<number> {
  const response = await fetch(`${MATRIX_SERVER}/_matrix/client/v3/register`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      username: TEST_USER,
      password: TEST_PASSWORD,
      auth: { type: 'm.login.registration_token', token },
    }),
  });
  return response.status;
}

// Helper function to register test user.
async function registerTestUser(): Promise<void> {
  try {
    // 200 = registered, 400 = user already exists (fine)
    let status = await registerWithToken(getRegistrationToken());
    if (status === 200 || status === 400) return;

    try {
      // Try to get bootstrap token from container logs
      // Works with both docker and podman
      let logs = '';
      try {
        logs = execSync('podman logs mages-matrix-server 2>&1', { encoding: 'utf8' });
      } catch {
        logs = execSync('docker logs mages-matrix-server 2>&1', { encoding: 'utf8' });
      }
      const m = logs.replace(/\x1b\[[0-9;]*m/g, '').match(/using the registration token (\S+)/);
      if (m) {
        status = await registerWithToken(m[1]);
        if (status === 200 || status === 400) return;
      }
    } catch { /* docker/podman not reachable from here */ }

    console.log(`User registration returned HTTP ${status} (user might already exist)`);
  } catch (error) {
    console.log('User registration error (might already exist):', error);
  }
}

// Helper function to login to Mages
async function login(page: any): Promise<void> {
  await page.goto('/');

  // Wait for login form to be visible
  // Mages uses Compose Multiplatform, so the selectors might be different
  await expect(page.locator('input[type="text"]')).toBeVisible({ timeout: 30000 });

  // Fill login form - Mages might use different field names
  // Try to find username, password, and homeserver fields
  const usernameField = page.locator('input[type="text"] >> nth=0');
  const passwordField = page.locator('input[type="password"] >> nth=0');
  const homeserverField = page.locator('input[type="text"] >> nth=1');
  const loginButton = page.locator('button:has-text("Login")').or(page.locator('button:has-text("Sign In")'));

  await usernameField.fill(TEST_USER);
  await passwordField.fill(TEST_PASSWORD);
  await homeserverField.fill(TEST_HOMESERVER);

  // Click login button
  await loginButton.click();

  // Wait for navigation after login
  // Mages should redirect to the main app or rooms screen
  await expect(page).toHaveURL(/\/(rooms|home|chat)?$/);

  // Wait for the app to load (this can take a while with Matrix sync)
  await expect(
    page.locator('button').or(page.locator('div[role="main"]'))
  ).toBeVisible({ timeout: 60000 });
}

// Helper to navigate to Todo List screen
async function navigateToTodoList(page: any): Promise<void> {
  // Look for Todo List button in the UI
  // Mages has a checklist icon in the TopAppBar
  const todoButton = page.locator('button[aria-label*="Todo"]').or(
    page.locator('button:has-text("Todo")').or(
    page.locator('button:has-text("Todo List")')
  ));
  
  if (await todoButton.count() > 0) {
    await todoButton.click();
    await page.waitForURL(/todo/);
  }
}

// Helper to create a new Todo List
async function createTodoList(page: any, listName?: string): Promise<void> {
  await navigateToTodoList(page);
  
  // Look for "Create New" or "+" button
  const createButton = page.locator('button:has-text("Create")').or(
    page.locator('button[aria-label*="Add"]').or(
    page.locator('button:has-text("New")')
  ));
  
  if (await createButton.count() > 0) {
    await createButton.click();
    
    // If there's a name input, fill it
    if (listName) {
      const nameInput = page.locator('input[placeholder*="Name"]').or(
        page.locator('input[type="text"]')
      );
      if (await nameInput.count() > 0) {
        await nameInput.fill(listName);
      }
    }
    
    // Click create/confirm button
    const confirmButton = page.locator('button:has-text("Create")').or(
      page.locator('button:has-text("OK")').or(
      page.locator('button:has-text("Confirm")')
    ));
    if (await confirmButton.count() > 0) {
      await confirmButton.click();
    }
    
    // Wait for the new list to appear
    await page.waitForTimeout(2000);
  }
}

// Helper to add a todo item
async function addTodo(page: any, todoText: string): Promise<void> {
  const addInput = page.locator('input[placeholder*="todo"]').or(
    page.locator('input[placeholder*="Add"]').or(
    page.locator('input[type="text"] >> nth=0')
  ));
  
  if (await addInput.count() > 0) {
    await addInput.fill(todoText);
    await addInput.press('Enter');
    
    // Wait for the todo to appear
    await expect(page.locator('text=' + todoText)).toBeVisible({ timeout: 15000 });
  }
}

// Helper to toggle a todo item
async function toggleTodo(page: any, todoText: string): Promise<void> {
  const todoItem = page.locator('text=' + todoText).locator('..');
  const checkbox = todoItem.locator('input[type="checkbox"]').or(
    todoItem.locator('[role="checkbox"]')
  );
  
  if (await checkbox.count() > 0) {
    await checkbox.click();
    await page.waitForTimeout(500);
  }
}

test.beforeAll(async () => {
  // Register test user before running tests
  await registerTestUser();
});

test.describe('Mages Todo List Feature', () => {
  test.beforeEach(async ({ page }) => {
    // Login before each test
    await login(page);
  });

  test('should display main app after login', async ({ page }) => {
    // Verify we're logged in by checking for main app elements
    await expect(
      page.locator('button').or(page.locator('nav')).or(page.locator('main'))
    ).toBeVisible({ timeout: 30000 });
  });

  test('should navigate to Todo List screen', async ({ page }) => {
    await navigateToTodoList(page);
    
    // Verify we're on the todo list screen
    await expect(
      page.locator('button:has-text("Create")').or(
      page.locator('text=Todo List')
    ))).toBeVisible({ timeout: 10000 });
  });

  test('should create a new todo list', async ({ page }) => {
    await navigateToTodoList(page);
    const beforeCount = await page.locator('li').or(page.locator('.room-item')).count();
    
    await createTodoList(page, `Test List ${Date.now()}`);
    
    // Wait for the new list to appear
    await page.waitForTimeout(2000);
    
    // Verify a new list was created
    const afterCount = await page.locator('li').or(page.locator('.room-item')).count();
    expect(afterCount).toBeGreaterThan(beforeCount);
  });

  test('should add a new todo item', async ({ page }) => {
    await navigateToTodoList(page);
    await createTodoList(page);
    
    const todoText = `Test todo ${Date.now()}`;
    await addTodo(page, todoText);
    
    // Verify the todo appears
    await expect(page.locator('text=' + todoText)).toBeVisible();
  });

  test('should mark todo as complete', async ({ page }) => {
    await navigateToTodoList(page);
    await createTodoList(page);
    
    const todoText = `Complete me ${Date.now()}`;
    await addTodo(page, todoText);
    
    // Toggle the todo
    await toggleTodo(page, todoText);
    
    // Verify it's marked as complete (might have a checkmark or completed class)
    const todoItem = page.locator('text=' + todoText).locator('..');
    await expect(
      todoItem.locator('.completed').or(
      todoItem.locator('[aria-checked="true"]')
    ))).toBeVisible({ timeout: 5000 });
  });

  test('should delete a todo item', async ({ page }) => {
    await navigateToTodoList(page);
    await createTodoList(page);
    
    const todoText = `Delete me ${Date.now()}`;
    await addTodo(page, todoText);
    
    // Find and click delete button
    const todoItem = page.locator('text=' + todoText).locator('..');
    const deleteButton = todoItem.locator('button[aria-label*="Delete"]').or(
      todoItem.locator('button:has-text("Delete")').or(
      todoItem.locator('button:has-text("×")').or(
      todoItem.locator('button:has-text("✕")')
    ));
    
    if (await deleteButton.count() > 0) {
      await deleteButton.click();
      await page.waitForTimeout(500);
      
      // Verify the todo is gone
      await expect(page.locator('text=' + todoText)).toHaveCount(0);
    }
  });

  test('should show sync status indicator', async ({ page }) => {
    await navigateToTodoList(page);
    
    // Look for sync status indicator
    const syncIndicator = page.locator('[aria-label*="sync"]').or(
      page.locator('text=Syncing').or(
      page.locator('text=Online').or(
      page.locator('text=Offline')
    )));
    
    // Sync status should be visible
    await expect(syncIndicator).toBeVisible({ timeout: 10000 });
  });

  test('should have manual refresh button', async ({ page }) => {
    await navigateToTodoList(page);
    
    // Look for refresh button
    const refreshButton = page.locator('button[aria-label*="refresh"]').or(
      page.locator('button:has-text("Refresh")')
    );
    
    // Refresh button should be visible
    await expect(refreshButton).toBeVisible({ timeout: 10000 });
  });

  test('should show error on invalid login', async ({ page }) => {
    await page.goto('/');

    // Fill with invalid credentials
    const usernameField = page.locator('input[type="text"] >> nth=0');
    const passwordField = page.locator('input[type="password"] >> nth=0');
    const homeserverField = page.locator('input[type="text"] >> nth=1');
    const loginButton = page.locator('button:has-text("Login")').or(page.locator('button:has-text("Sign In")'));

    await usernameField.fill('invaliduser');
    await passwordField.fill('wrongpassword');
    await homeserverField.fill(TEST_HOMESERVER);

    // Click login
    await loginButton.click();

    // Should show error and stay on login page
    await expect(
      page.locator('text=Login failed').or(
      page.locator('text=Invalid').or(
      page.locator('text=Error')
    ))
    ).toBeVisible({ timeout: 10000 });
    
    // Should still be on login page
    await expect(usernameField).toBeVisible();
  });
});

test.describe('Mages Todo Notifications', () => {
  test.beforeEach(async ({ page }) => {
    await login(page);
  });

  test('should navigate to notifications settings', async ({ page }) => {
    // Look for settings button
    const settingsButton = page.locator('button[aria-label*="Settings"]').or(
      page.locator('button:has-text("Settings")')
    );
    
    if (await settingsButton.count() > 0) {
      await settingsButton.click();
      
      // Look for notifications section
      await expect(
        page.locator('text=Notifications').or(
        page.locator('text=Todo')
      ))).toBeVisible({ timeout: 10000 });
    }
  });
});
