# 🎨 Matrix ToDo - Implementation Canvas

> **A Canvas for Building Todo Applications on Matrix**
> *Copy this template to implement Matrix-based todo lists in your own agent or application.*

---

## 📌 Overview

This canvas provides a complete blueprint for implementing a **Matrix-based todo application** where each todo list is a Matrix room. This architecture leverages Matrix's built-in synchronization, persistence, and collaboration features.

**Core Concept:** One Matrix Room = One Todo List

---

## 🏗️ Architecture Diagram

```
┌─────────────────────────────────────────────────────────────────┐
│                        MATRIX SERVER                              │
├─────────────────────────────────────────────────────────────────┤
│                                                                  │
│  ┌─────────────────┐    ┌─────────────────┐    ┌─────────────┐ │
│  │   Room:         │    │   Room:         │    │   Room:     │ │
│  │   "Work Tasks"  │    │   "Shopping"    │    │   "Ideas"  │ │
│  │                 │    │                 │    │             │ │
│  │  ┌───────────┐  │    │  ┌───────────┐  │    │  ┌───────┐ │ │
│  │  │ State:    │  │    │  │ State:    │  │    │  │ State │ │ │
│  │  │ list meta │  │    │  │ list meta │  │    │  │ meta  │ │ │
│  │  └───────────┘  │    │  └───────────┘  │    │  └───────┘ │ │
│  │                 │    │                 │    │             │ │
│  │  ┌───────────┐  │    │  ┌───────────┐  │    │  ┌───────┐ │ │
│  │  │ Todo Item │◄─┼───►│ Todo Item │  │    │  │ Todo │ │ │
│  │  └───────────┘  │    │  └───────────┘  │    │  │ Item │ │ │
│  │                 │    │                 │    │  └───────┘ │ │
│  │  ┌───────────┐  │    │  ┌───────────┐  │    │             │ │
│  │  │ Toggle    │  │    │  │ Delete    │  │    │             │ │
│  │  │ Event     │  │    │  │ Event     │  │    │             │ │
│  │  └───────────┘  │    │  └───────────┘  │    │             │ │
│  └─────────────────┘    └─────────────────┘    └─────────────┘ │
│                                                                  │
└─────────────────────────────────────────────────────────────────┘
                              ▲
                              │ Sync API
                              ▼
┌─────────────────────────────────────────────────────────────────┐
│                      CLIENT APPLICATIONS                          │
├─────────────────────────────────────────────────────────────────┤
│  ┌─────────────┐    ┌─────────────┐    ┌─────────────┐            │
│  │   Mobile    │    │   Desktop   │    │   Web App   │            │
│  │   App       │    │   Client    │    │             │            │
│  └─────────────┘    └─────────────┘    └─────────────┘            │
└─────────────────────────────────────────────────────────────────┘
```

---

## 📋 Implementation Checklist

- [ ] Set up Matrix client connection
- [ ] Implement room creation for new todo lists
- [ ] Create custom event types and schemas
- [ ] Implement todo item CRUD operations
- [ ] Set up real-time sync with Matrix API
- [ ] Add local caching for offline support
- [ ] Implement UI for todo management
- [ ] Add sharing/collaboration features

---

## 🎯 Step 1: Matrix Client Setup

### Required Dependencies

```bash
# For JavaScript/TypeScript
npm install @matrix-org/matrix-js-sdk

# For Rust
# Add to Cargo.toml
[dependencies]
matrix-sdk = "0.6.0"

# For Python
pip install matrix-nio
```

### Basic Client Initialization

```javascript
// JavaScript Example
import { createClient } from '@matrix-org/matrix-js-sdk';

const client = createClient({
  baseUrl: 'https://matrix.org',
  accessToken: localStorage.getItem('matrix_token'),
  userId: localStorage.getItem('matrix_user_id'),
  deviceId: localStorage.getItem('matrix_device_id')
});
```

```rust
// Rust Example
use matrix_sdk::Client;

let client = Client::new("https://matrix.org")?;
client.restore_session(&session).await?;
```

```python
# Python Example
from nio import AsyncClient

client = AsyncClient("https://matrix.org", "@user:matrix.org")
```

---

## 📦 Step 2: Custom Event Types & Schemas

### Event Type Definitions

| Event Type | Purpose | Storage Location | Required Fields |
|------------|---------|------------------|-----------------|
| `custom.todo.list` | Todo list metadata | Room State | `name`, `created_at`, `created_by` |
| `custom.todo.item` | Todo item | Timeline | `id`, `text`, `completed`, `created_at` |
| `custom.todo.toggle` | Toggle complete status | Timeline | `item_id`, `completed`, `toggled_at` |
| `custom.todo.delete` | Delete todo item | Timeline | `item_id`, `deleted_at` |
| `custom.todo.edit` | Edit todo text | Timeline | `item_id`, `text`, `edited_at` |

### TypeScript Interfaces

```typescript
// Todo List Metadata (Room State)
export interface TodoListMetadata {
  name: string;
  description?: string;
  created_at: number;
  created_by: string;
  color?: string;
  is_public: boolean;
  icon?: string;
}

// Todo Item (Timeline Event)
export interface MatrixTodoItem {
  id: string;              // Unique identifier
  text: string;            // Todo text
  completed: boolean;     // Completion status
  created_at: number;     // Timestamp
  created_by: string;      // User ID
  due_date?: string;       // Optional due date
  priority?: 'low' | 'medium' | 'high';
  tags?: string[];         // Optional tags
}

// Action Events (Timeline Events with Relations)
export interface MatrixTodoToggle {
  item_id: string;
  completed: boolean;
  toggled_at: number;
  toggled_by: string;
}

export interface MatrixTodoDelete {
  item_id: string;
  deleted_at: number;
  deleted_by: string;
}

export interface MatrixTodoEdit {
  item_id: string;
  text: string;
  edited_at: number;
  edited_by: string;
}
```

---

## 🏛️ Step 3: Room Management (Todo List Management)

### Create a New Todo List (Room)

```javascript
async function createTodoList(name, description = '', isPublic = false) {
  // Create the room
  const roomId = await client.createRoom({
    name: name,
    topic: description,
    preset: isPublic ? 'public_chat' : 'private_chat',
    invite: [],
    creation_content: {
      'm.federate': false
    }
  });
  
  // Set todo list metadata as room state
  await client.sendStateEvent(roomId, 'custom.todo.list', '', {
    name: name,
    description: description,
    created_at: Date.now(),
    created_by: client.getUserId(),
    is_public: isPublic,
    color: '#4285f4'
  });
  
  return roomId;
}
```

### Get All Todo Lists (Rooms)

```javascript
async function getTodoLists() {
  const rooms = await client.getRooms();
  const todoLists = [];
  
  for (const room of rooms) {
    const state = await client.getRoomState(room.roomId);
    const todoListEvent = state.find(e => e.type === 'custom.todo.list');
    
    if (todoListEvent) {
      todoLists.push({
        roomId: room.roomId,
        name: todoListEvent.content.name,
        description: todoListEvent.content.description,
        metadata: todoListEvent.content
      });
    }
  }
  
  return todoLists;
}
```

### Delete a Todo List (Room)

```javascript
async function deleteTodoList(roomId) {
  // Leave the room (archive it)
  await client.leaveRoom(roomId);
  
  // Or for complete deletion (admin only)
  // await client.forgetRoom(roomId);
}
```

---

## 📝 Step 4: Todo Item Operations

### Add a Todo Item

```javascript
async function addTodoItem(roomId, text, priority = 'medium', dueDate = null) {
  const todoId = `todo_${Date.now()}_${Math.random().toString(36).substr(2, 9)}`;
  
  const eventId = await client.sendEvent(roomId, 'custom.todo.item', {
    id: todoId,
    text: text,
    completed: false,
    created_at: Date.now(),
    created_by: client.getUserId(),
    priority: priority,
    due_date: dueDate
  });
  
  return { todoId, eventId };
}
```

### Toggle Todo Completion

```javascript
async function toggleTodo(roomId, todoId, completed, originalEventId) {
  await client.sendEvent(roomId, 'custom.todo.toggle', {
    item_id: todoId,
    completed: completed,
    toggled_at: Date.now(),
    toggled_by: client.getUserId()
  }, {
    'm.relates_to': {
      event_id: originalEventId,
      rel_type: 'm.reference'
    }
  });
}
```

### Edit Todo Text

```javascript
async function editTodo(roomId, todoId, newText, originalEventId) {
  await client.sendEvent(roomId, 'custom.todo.edit', {
    item_id: todoId,
    text: newText,
    edited_at: Date.now(),
    edited_by: client.getUserId()
  }, {
    'm.relates_to': {
      event_id: originalEventId,
      rel_type: 'm.replace'
    }
  });
}
```

### Delete Todo Item

```javascript
async function deleteTodo(roomId, todoId, originalEventId) {
  await client.sendEvent(roomId, 'custom.todo.delete', {
    item_id: todoId,
    deleted_at: Date.now(),
    deleted_by: client.getUserId()
  }, {
    'm.relates_to': {
      event_id: originalEventId,
      rel_type: 'm.reference'
    }
  });
}
```

---

## 🔄 Step 5: Data Synchronization

### Sync Todo List from Room

```javascript
async function syncTodoList(roomId) {
  // Get room state for metadata
  const state = await client.getRoomState(roomId);
  const metadataEvent = state.find(e => e.type === 'custom.todo.list');
  
  if (!metadataEvent) {
    throw new Error('Not a todo list room');
  }
  
  const metadata = metadataEvent.content;
  
  // Get timeline for todo items
  const timeline = await client.getRoomEventTimeline(roomId, '', '/');
  
  // Process events to build todo list
  const todoItems = [];
  const todoMap = new Map(); // id -> todo item
  
  for (const event of timeline.events) {
    switch (event.type) {
      case 'custom.todo.item':
        todoMap.set(event.content.id, {
          ...event.content,
          eventId: event.event_id,
          completed: false
        });
        break;
        
      case 'custom.todo.toggle':
        const todo = todoMap.get(event.content.item_id);
        if (todo) {
          todo.completed = event.content.completed;
        }
        break;
        
      case 'custom.todo.edit':
        const todoToEdit = todoMap.get(event.content.item_id);
        if (todoToEdit) {
          todoToEdit.text = event.content.text;
        }
        break;
        
      case 'custom.todo.delete':
        todoMap.delete(event.content.item_id);
        break;
    }
  }
  
  return {
    roomId,
    metadata,
    items: Array.from(todoMap.values())
  };
}
```

### Real-Time Sync with Matrix Sync API

```javascript
// Start syncing
client.startClient();

// Listen for new events
client.on('RoomEvent', (roomId, event) => {
  if (event.type.startsWith('custom.todo.')) {
    // Update local state
    handleTodoEvent(roomId, event);
  }
});

function handleTodoEvent(roomId, event) {
  switch (event.type) {
    case 'custom.todo.item':
      // Add new todo
      addTodoLocally(roomId, event.content, event.event_id);
      break;
      
    case 'custom.todo.toggle':
      // Update completion status
      toggleTodoLocally(roomId, event.content.item_id, event.content.completed);
      break;
      
    case 'custom.todo.edit':
      // Update todo text
      editTodoLocally(roomId, event.content.item_id, event.content.text);
      break;
      
    case 'custom.todo.delete':
      // Remove todo
      deleteTodoLocally(roomId, event.content.item_id);
      break;
  }
}
```

---

## 💾 Step 6: Local Caching & Offline Support

### Cache Structure

```javascript
// Local storage structure
const cache = {
  todoLists: [
    {
      roomId: '!room1:matrix.org',
      name: 'Work Tasks',
      metadata: { ... },
      items: [
        {
          id: 'todo_123',
          text: 'Finish report',
          completed: false,
          eventId: '$event123',
          created_at: 1700000000
        }
      ],
      lastSync: 1700000100
    }
  ],
  syncToken: 's123_456_789'
};
```

### Save to Local Storage

```javascript
function saveToLocalStorage() {
  localStorage.setItem('matrix-todo-cache', JSON.stringify(cache));
}

function loadFromLocalStorage() {
  const cached = localStorage.getItem('matrix-todo-cache');
  return cached ? JSON.parse(cached) : { todoLists: [], syncToken: null };
}
```

### Sync with Server

```javascript
async function syncWithServer() {
  const cache = loadFromLocalStorage();
  
  // Get changes from server
  const syncData = await client.sync(
    cache.syncToken || undefined,
    '/sync',
    { filter: JSON.stringify({ room: { timeline: { limit: 50 } } }) }
  );
  
  // Process new events
  for (const [roomId, roomData] of Object.entries(syncData.rooms.join || {})) {
    const todoList = cache.todoLists.find(t => t.roomId === roomId);
    if (todoList) {
      // Update existing todo list
      await syncTodoList(roomId);
    }
  }
  
  // Process new rooms
  for (const [roomId, roomData] of Object.entries(syncData.rooms.invite || {})) {
    // Check if it's a todo list room
    const state = await client.getRoomState(roomId);
    const todoListEvent = state.find(e => e.type === 'custom.todo.list');
    if (todoListEvent) {
      cache.todoLists.push(await syncTodoList(roomId));
    }
  }
  
  // Update sync token
  cache.syncToken = syncData.next_batch;
  saveToLocalStorage();
  
  return syncData;
}
```

---

## 👥 Step 7: Sharing & Collaboration

### Share a Todo List

```javascript
async function shareTodoList(roomId, userId) {
  // Invite user to the room
  await client.invite(roomId, userId);
  
  // Optional: Send a message explaining the room
  await client.sendMessage(roomId, {
    msgtype: 'm.text',
    body: `${userId} has been invited to this todo list. Add, complete, or delete todos!`
  });
}
```

### Get Shared Todo Lists

```javascript
async function getSharedTodoLists() {
  const rooms = await client.getRooms();
  const sharedLists = [];
  
  for (const room of rooms) {
    if (room.membership !== 'join') continue;
    
    const members = await client.getRoomMembers(room.roomId);
    if (members.length > 1) { // More than just me
      const state = await client.getRoomState(room.roomId);
      const todoListEvent = state.find(e => e.type === 'custom.todo.list');
      
      if (todoListEvent) {
        sharedLists.push({
          roomId: room.roomId,
          name: todoListEvent.content.name,
          sharedWith: members
            .filter(m => m.userId !== client.getUserId())
            .map(m => m.userId)
        });
      }
    }
  }
  
  return sharedLists;
}
```

---

## 🎨 Step 8: UI Components (React Example)

### Todo List Component

```tsx
import React, { useState, useEffect } from 'react';
import { useMatrixClient } from './MatrixContext';

interface TodoListProps {
  roomId: string;
  name: string;
  onDelete: () => void;
}

export function TodoList({ roomId, name, onDelete }: TodoListProps) {
  const client = useMatrixClient();
  const [todos, setTodos] = useState<TodoItem[]>([]);
  const [newTodo, setNewTodo] = useState('');
  
  useEffect(() => {
    loadTodos();
    
    // Listen for real-time updates
    const handleEvent = (roomId: string, event: any) => {
      if (event.type.startsWith('custom.todo.')) {
        loadTodos();
      }
    };
    
    client.on('RoomEvent', handleEvent);
    return () => client.off('RoomEvent', handleEvent);
  }, [roomId]);
  
  async function loadTodos() {
    const todoList = await syncTodoList(roomId);
    setTodos(todoList.items);
  }
  
  async function handleAddTodo() {
    if (!newTodo.trim()) return;
    
    await addTodoItem(roomId, newTodo);
    setNewTodo('');
  }
  
  async function handleToggle(todoId: string, completed: boolean, eventId: string) {
    await toggleTodo(roomId, todoId, !completed, eventId);
  }
  
  async function handleDelete(todoId: string, eventId: string) {
    await deleteTodo(roomId, todoId, eventId);
  }
  
  return (
    <div className="todo-list">
      <div className="todo-list-header">
        <h2>{name}</h2>
        <button onClick={onDelete} className="delete-btn">
          🗑️ Delete List
        </button>
      </div>
      
      <div className="add-todo">
        <input
          type="text"
          value={newTodo}
          onChange={(e) => setNewTodo(e.target.value)}
          onKeyPress={(e) => e.key === 'Enter' && handleAddTodo()}
          placeholder="Add a new todo..."
        />
        <button onClick={handleAddTodo}>Add</button>
      </div>
      
      <ul className="todo-items">
        {todos.map(todo => (
          <li key={todo.id} className={todo.completed ? 'completed' : ''}>
            <input
              type="checkbox"
              checked={todo.completed}
              onChange={() => handleToggle(todo.id, todo.completed, todo.eventId)}
            />
            <span>{todo.text}</span>
            <button 
              onClick={() => handleDelete(todo.id, todo.eventId)}
              className="delete-todo"
            >
              ×
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}
```

### Main App Component

```tsx
import React, { useState, useEffect } from 'react';
import { TodoList } from './TodoList';
import { useMatrixClient } from './MatrixContext';

export function App() {
  const client = useMatrixClient();
  const [todoLists, setTodoLists] = useState<TodoList[]>([]);
  const [newListName, setNewListName] = useState('');
  
  useEffect(() => {
    loadTodoLists();
  }, []);
  
  async function loadTodoLists() {
    const lists = await getTodoLists();
    setTodoLists(lists);
  }
  
  async function handleCreateList() {
    if (!newListName.trim()) return;
    
    const roomId = await createTodoList(newListName);
    setTodoLists([...todoLists, {
      roomId,
      name: newListName,
      metadata: { name: newListName, created_at: Date.now() }
    }]);
    setNewListName('');
  }
  
  async function handleDeleteList(roomId: string) {
    await deleteTodoList(roomId);
    setTodoLists(todoLists.filter(list => list.roomId !== roomId));
  }
  
  return (
    <div className="app">
      <header>
        <h1>Matrix ToDo</h1>
        <div className="create-list">
          <input
            type="text"
            value={newListName}
            onChange={(e) => setNewListName(e.target.value)}
            onKeyPress={(e) => e.key === 'Enter' && handleCreateList()}
            placeholder="New todo list name..."
          />
          <button onClick={handleCreateList}>Create List</button>
        </div>
      </header>
      
      <div className="todo-lists">
        {todoLists.map(list => (
          <TodoList
            key={list.roomId}
            roomId={list.roomId}
            name={list.name}
            onDelete={() => handleDeleteList(list.roomId)}
          />
        ))}
      </div>
    </div>
  );
}
```

---

## 🔐 Step 9: Authentication

### Login Flow

```javascript
async function login(homeserver, username, password) {
  const client = createClient({
    baseUrl: `https://${homeserver}`,
  });
  
  try {
    const response = await client.login('m.login.password', {
      user: username,
      password: password,
    });
    
    // Save session
    localStorage.setItem('matrix_token', response.access_token);
    localStorage.setItem('matrix_user_id', response.user_id);
    localStorage.setItem('matrix_device_id', response.device_id);
    localStorage.setItem('matrix_homeserver', homeserver);
    
    return client;
  } catch (error) {
    throw new Error('Login failed: ' + error.message);
  }
}
```

### Logout Flow

```javascript
async function logout(client) {
  try {
    await client.logout();
  } catch (error) {
    console.error('Logout error:', error);
  } finally {
    // Clear session
    localStorage.removeItem('matrix_token');
    localStorage.removeItem('matrix_user_id');
    localStorage.removeItem('matrix_device_id');
    localStorage.removeItem('matrix_homeserver');
  }
}
```

### Session Restoration

```javascript
async function restoreSession() {
  const token = localStorage.getItem('matrix_token');
  const userId = localStorage.getItem('matrix_user_id');
  const deviceId = localStorage.getItem('matrix_device_id');
  const homeserver = localStorage.getItem('matrix_homeserver');
  
  if (!token || !userId || !homeserver) {
    return null;
  }
  
  const client = createClient({
    baseUrl: `https://${homeserver}`,
    accessToken: token,
    userId: userId,
    deviceId: deviceId,
  });
  
  try {
    // Test the session
    await client.getUserId();
    return client;
  } catch (error) {
    // Session invalid, clear it
    localStorage.removeItem('matrix_token');
    localStorage.removeItem('matrix_user_id');
    localStorage.removeItem('matrix_device_id');
    return null;
  }
}
```

---

## 📊 Step 10: Event Processing & Conflict Resolution

### Handling Event Order

Matrix events can arrive out of order. Use event timestamps and relations:

```javascript
function processEvents(events) {
  // Sort by origin_server_ts (server timestamp)
  const sortedEvents = [...events].sort(
    (a, b) => a.origin_server_ts - b.origin_server_ts
  );
  
  // Process in order
  for (const event of sortedEvents) {
    processEvent(event);
  }
}
```

### Conflict Resolution

When the same todo is modified by multiple users:

```javascript
function resolveConflicts(currentTodo, newEvent) {
  // Use the latest event based on timestamp
  if (newEvent.origin_server_ts > currentTodo.last_updated) {
    return {
      ...currentTodo,
      ...applyEvent(currentTodo, newEvent),
      last_updated: newEvent.origin_server_ts
    };
  }
  return currentTodo;
}
```

---

## 🎓 Best Practices

### 1. Event Validation
```javascript
function isValidTodoItem(content) {
  return content && 
    typeof content.id === 'string' &&
    typeof content.text === 'string' &&
    typeof content.completed === 'boolean' &&
    typeof content.created_at === 'number' &&
    typeof content.created_by === 'string';
}
```

### 2. Rate Limiting
```javascript
const RATE_LIMIT = 1000; // 1 second between requests
let lastRequest = 0;

async function rateLimitedRequest(fn) {
  const now = Date.now();
  const waitTime = lastRequest + RATE_LIMIT - now;
  
  if (waitTime > 0) {
    await new Promise(resolve => setTimeout(resolve, waitTime));
  }
  
  lastRequest = Date.now();
  return fn();
}
```

### 3. Error Handling
```javascript
async function safeMatrixRequest(fn) {
  try {
    return await fn();
  } catch (error) {
    if (error.name === 'ConnectionError') {
      // Retry with exponential backoff
      await new Promise(resolve => setTimeout(resolve, 1000));
      return safeMatrixRequest(fn);
    }
    throw error;
  }
}
```

### 4. Batch Operations
```javascript
async function batchAddTodos(roomId, todoTexts) {
  const promises = todoTexts.map(text => 
    addTodoItem(roomId, text)
  );
  return Promise.all(promises);
}
```

---

## 📚 Additional Resources

### Matrix Specifications
- [Matrix Client-Server API](https://matrix.org/docs/spec/client_server/latest)
- [Matrix Room Events](https://matrix.org/docs/spec/client_server/latest#room-events)
- [Matrix Sync API](https://matrix.org/docs/spec/client_server/latest#syncing)

### Libraries
- [matrix-js-sdk](https://github.com/matrix-org/matrix-js-sdk) (JavaScript)
- [matrix-rust-sdk](https://github.com/matrix-org/matrix-rust-sdk) (Rust)
- [matrix-nio](https://github.com/poljar/matrix-nio) (Python)
- [matrix-sdk-bridge](https://github.com/seucra/matrix-sdk-bridge) (Rust + WASM)

### Example Projects
- [Matrix ToDo](https://github.com/Janbk/Matrix-ToDo) (This project)
- [Element Web](https://github.com/vector-im/element-web) (Reference Matrix client)

---

## 🎯 Summary

This canvas provides everything you need to implement a Matrix-based todo application:

1. ✅ **Architecture**: Todo lists as Matrix rooms
2. ✅ **Event Types**: Custom events for todo operations
3. ✅ **Client Setup**: Matrix client initialization
4. ✅ **Room Management**: Create, list, delete todo lists
5. ✅ **Todo Operations**: Add, toggle, edit, delete todos
6. ✅ **Sync**: Real-time synchronization
7. ✅ **Offline Support**: Local caching
8. ✅ **Collaboration**: Sharing and multi-user support
9. ✅ **UI**: React component examples
10. ✅ **Auth**: Login, logout, session restoration

**Key Insight**: By using Matrix rooms as data containers, you get persistence, synchronization, and collaboration for free!

---

## 🚀 Next Steps

1. **Copy this canvas** to your project
2. **Choose your language** (JavaScript, Rust, Python, etc.)
3. **Implement the Matrix client** setup
4. **Start with room creation** and todo item events
5. **Add sync** for real-time updates
6. **Build your UI** or API
7. **Test with a Matrix server** (Continuwuity, Synapse, or matrix.org)

---

> **Happy Building!** 🎨
> *This canvas is designed to be copied, modified, and extended for your own Matrix-based applications.*
