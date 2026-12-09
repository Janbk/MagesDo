package org.mlm.mages.todo

import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.mlm.mages.MatrixService
import org.mlm.mages.matrix.MatrixPort
import org.mlm.mages.ui.viewmodel.BaseViewModel

class TodoViewModel(
    private val service: MatrixService,
) : BaseViewModel<TodoScreenState>(TodoScreenState.Loading) {
    
    // Try to use persistent cache, fall back to in-memory cache
    private val cache: TodoCache
    
    // Sync status observation
    private var syncObserverJob: Job? = null
    
    // Track if we're currently syncing
    private var isSyncing = false

    init {
        // Initialize cache
        cache = try {
            val persistentCache = TodoPersistentCache()
            // Initialize in a non-blocking way
            launch {
                runCatching { persistentCache.init() }
            }
            persistentCache
        } catch (e: Exception) {
            // Fall back to in-memory cache
            TodoCache()
        }
        
        // Start observing Matrix sync status
        startSyncObserver()
        
        // Initial load
        loadTodoRooms()
    }

    /// Start observing Matrix sync status to trigger refreshes
    private fun startSyncObserver() {
        syncObserverJob = launch {
            service.syncStatus.collect { syncStatus ->
                handleSyncStatusChange(syncStatus)
            }
        }
    }

    /// Handle changes in Matrix sync status
    private suspend fun handleSyncStatusChange(syncStatus: MatrixPort.SyncStatus?) {
        when (syncStatus?.phase) {
            MatrixPort.SyncPhase.Idle -> {
                // Sync completed, refresh todo rooms
                if (isSyncing) {
                    isSyncing = false
                    refreshAfterSync()
                }
            }
            MatrixPort.SyncPhase.Running -> {
                // Sync is running
                isSyncing = true
                _state.update { currentState ->
                    when (currentState) {
                        is TodoScreenState.Content -> currentState.copy(syncStatus = SyncStatus.SYNCING)
                        else -> currentState
                    }
                }
            }
            MatrixPort.SyncPhase.BackingOff, MatrixPort.SyncPhase.Error -> {
                // Sync error, try to use cache
                isSyncing = false
                if (_state.value !is TodoScreenState.Content || 
                    (_state.value as? TodoScreenState.Content)?.isFromCache != true) {
                    loadFromCache()
                }
            }
            null -> {
                // Not syncing, might be offline
                if (!isSyncing) {
                    // Check if we have cached data
                    val cachedRooms = cache.getAll()
                    if (cachedRooms.isNotEmpty()) {
                        _state.update { currentState ->
                            when (currentState) {
                                is TodoScreenState.Content -> currentState.copy(
                                    syncStatus = SyncStatus.OFFLINE,
                                    isFromCache = true
                                )
                                else -> TodoScreenState.Content(
                                    rooms = cachedRooms,
                                    selectedRoom = cachedRooms.firstOrNull(),
                                    syncStatus = SyncStatus.OFFLINE,
                                    isFromCache = true,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    /// Refresh todo rooms after sync completes
    private suspend fun refreshAfterSync() {
        try {
            val rooms = service.port.getTodoRooms()
            cache.saveAll(rooms)
            
            val selectedRoom = when (val currentState = _state.value) {
                is TodoScreenState.Content -> currentState.selectedRoom
                else -> rooms.firstOrNull()
            }
            
            _state.update {
                TodoScreenState.Content(
                    rooms = rooms,
                    selectedRoom = selectedRoom,
                    syncStatus = SyncStatus.ONLINE,
                    isFromCache = false,
                )
            }
        } catch (e: Exception) {
            // If refresh fails, check cache
            loadFromCache()
        }
    }

    override fun onCleared() {
        syncObserverJob?.cancel()
        super.onCleared()
    }

    fun onEvent(event: TodoEvent) {
        when (event) {
            is TodoEvent.CreateRoom -> createTodoRoom(event.name, event.description)
            is TodoEvent.SelectRoom -> selectRoom(event.room)
            is TodoEvent.AddTodo -> addTodoItem(event.roomId, event.text)
            is TodoEvent.ToggleTodo -> toggleTodoItem(event.roomId, event.itemId, event.completed)
            is TodoEvent.DeleteTodo -> deleteTodoItem(event.roomId, event.itemId)
            is TodoEvent.EditTodo -> editTodoItem(event.roomId, event.itemId, event.newText)
            is TodoEvent.LoadTodos -> loadRoomTodos(event.roomId)
            TodoEvent.Refresh -> loadTodoRooms()
            TodoEvent.ManualRefresh -> manualRefresh()
        }
    }

    /// Manual refresh triggered by user
    private fun manualRefresh() {
        launch {
            // Set syncing status
            _state.update { currentState ->
                when (currentState) {
                    is TodoScreenState.Content -> currentState.copy(syncStatus = SyncStatus.SYNCING)
                    else -> currentState
                }
            }
            
            // Trigger a Matrix sync and wait for it to complete
            try {
                // Start supervised sync if not already running
                service.startSupervisedSync()
                
                // Wait a bit for sync to start, then refresh
                delay(1000)
                
                // Force refresh from network
                val rooms = service.port.getTodoRooms()
                cache.saveAll(rooms)
                
                val selectedRoom = when (val currentState = _state.value) {
                    is TodoScreenState.Content -> currentState.selectedRoom
                    else -> rooms.firstOrNull()
                }
                
                _state.update {
                    TodoScreenState.Content(
                        rooms = rooms,
                        selectedRoom = selectedRoom,
                        syncStatus = SyncStatus.ONLINE,
                        isFromCache = false,
                    )
                }
            } catch (e: Exception) {
                // Show error but keep current data
                _state.update { currentState ->
                    when (currentState) {
                        is TodoScreenState.Content -> currentState.copy(
                            syncStatus = SyncStatus.OFFLINE,
                            isFromCache = true
                        )
                        else -> currentState
                    }
                }
            }
        }
    }

    private fun loadTodoRooms() {
        launch {
            _state.value = TodoScreenState.Loading
            try {
                val rooms = service.port.getTodoRooms()
                // Cache the rooms
                cache.saveAll(rooms)
                
                val selectedRoom = when (val currentState = _state.value) {
                    is TodoScreenState.Content -> currentState.selectedRoom
                    else -> rooms.firstOrNull()
                }
                _state.update {
                    TodoScreenState.Content(
                        rooms = rooms,
                        selectedRoom = selectedRoom,
                        syncStatus = SyncStatus.ONLINE,
                        isFromCache = false,
                    )
                }
            } catch (e: Exception) {
                // If online fetch fails, try to load from cache
                loadFromCache()
            }
        }
    }

    /// Load todo rooms from cache (for offline support)
    private suspend fun loadFromCache() {
        val cachedRooms = cache.getAll()
        if (cachedRooms.isNotEmpty()) {
            val selectedRoom = when (val currentState = _state.value) {
                is TodoScreenState.Content -> currentState.selectedRoom
                else -> cachedRooms.firstOrNull()
            }
            _state.update {
                TodoScreenState.Content(
                    rooms = cachedRooms,
                    selectedRoom = selectedRoom,
                    syncStatus = SyncStatus.OFFLINE,
                    isFromCache = true,
                )
            }
        } else {
            _state.value = TodoScreenState.Error("Failed to load todo rooms and no cache available")
        }
    }

    private fun createTodoRoom(name: String, description: String?) {
        launch {
            try {
                service.port.createTodoRoom(name, description)
                // Invalidate cache and reload
                cache.clear()
                loadTodoRooms()
            } catch (e: Exception) {
                _state.value = TodoScreenState.Error(e.message ?: "Failed to create todo room")
            }
        }
    }

    private fun selectRoom(room: TodoRoom) {
        _state.update { currentState ->
            when (currentState) {
                is TodoScreenState.Content -> currentState.copy(selectedRoom = room)
                else -> currentState
            }
        }
    }

    private fun loadRoomTodos(roomId: String) {
        launch {
            try {
                val room = service.port.loadTodoRoom(roomId)
                // Update cache
                cache.save(room)
                
                _state.update { currentState ->
                    when (currentState) {
                        is TodoScreenState.Content -> {
                            val updatedRooms = currentState.rooms.map {
                                if (it.roomId == room.roomId) room else it
                            }
                            currentState.copy(
                                rooms = updatedRooms,
                                selectedRoom = room,
                                syncStatus = SyncStatus.ONLINE,
                                isFromCache = false,
                            )
                        }
                        else -> currentState
                    }
                }
            } catch (e: Exception) {
                // Try to load from cache
                val cachedRoom = cache.get(roomId)
                if (cachedRoom != null) {
                    _state.update { currentState ->
                        when (currentState) {
                            is TodoScreenState.Content -> {
                                val updatedRooms = currentState.rooms.map {
                                    if (it.roomId == roomId) cachedRoom else it
                                }
                                currentState.copy(
                                    rooms = updatedRooms,
                                    selectedRoom = cachedRoom,
                                    syncStatus = SyncStatus.OFFLINE,
                                    isFromCache = true,
                                )
                            }
                            else -> currentState
                        }
                    }
                } else {
                    _state.value = TodoScreenState.Error(e.message ?: "Failed to load todos")
                }
            }
        }
    }

    private fun addTodoItem(roomId: String, text: String) {
        launch {
            try {
                val newTodo = service.port.addTodoItem(roomId, text)
                _state.update { currentState ->
                    when (currentState) {
                        is TodoScreenState.Content -> {
                            val updatedRooms = currentState.rooms.map { room ->
                                if (room.roomId == roomId) {
                                    val updatedRoom = room.copy(todos = room.todos + listOf(newTodo))
                                    // Update cache
                                    cache.save(updatedRoom)
                                    updatedRoom
                                } else {
                                    room
                                }
                            }
                            currentState.copy(rooms = updatedRooms)
                        }
                        else -> currentState
                    }
                }
            } catch (e: Exception) {
                _state.value = TodoScreenState.Error(e.message ?: "Failed to add todo")
            }
        }
    }

    private fun toggleTodoItem(roomId: String, itemId: String, completed: Boolean) {
        launch {
            try {
                service.port.toggleTodoItem(roomId, itemId, completed, null)
                _state.update { currentState ->
                    when (currentState) {
                        is TodoScreenState.Content -> {
                            val updatedRooms = currentState.rooms.map { room ->
                                if (room.roomId == roomId) {
                                    val updatedRoom = room.copy(
                                        todos = room.todos.map { todo ->
                                            if (todo.id == itemId) todo.copy(completed = completed) else todo
                                        }
                                    )
                                    // Update cache
                                    cache.save(updatedRoom)
                                    updatedRoom
                                } else {
                                    room
                                }
                            }
                            currentState.copy(rooms = updatedRooms)
                        }
                        else -> currentState
                    }
                }
            } catch (e: Exception) {
                _state.value = TodoScreenState.Error(e.message ?: "Failed to toggle todo")
            }
        }
    }

    private fun deleteTodoItem(roomId: String, itemId: String) {
        launch {
            try {
                service.port.deleteTodoItem(roomId, itemId, null)
                _state.update { currentState ->
                    when (currentState) {
                        is TodoScreenState.Content -> {
                            val updatedRooms = currentState.rooms.map { room ->
                                if (room.roomId == roomId) {
                                    val updatedRoom = room.copy(todos = room.todos.filter { it.id != itemId })
                                    // Update cache
                                    cache.save(updatedRoom)
                                    updatedRoom
                                } else {
                                    room
                                }
                            }
                            currentState.copy(rooms = updatedRooms)
                        }
                        else -> currentState
                    }
                }
            } catch (e: Exception) {
                _state.value = TodoScreenState.Error(e.message ?: "Failed to delete todo")
            }
        }
    }

    private fun editTodoItem(roomId: String, itemId: String, newText: String) {
        launch {
            try {
                service.port.editTodoItem(roomId, itemId, newText, null)
                _state.update { currentState ->
                    when (currentState) {
                        is TodoScreenState.Content -> {
                            val updatedRooms = currentState.rooms.map { room ->
                                if (room.roomId == roomId) {
                                    val updatedRoom = room.copy(
                                        todos = room.todos.map { todo ->
                                            if (todo.id == itemId) todo.copy(text = newText) else todo
                                        }
                                    )
                                    // Update cache
                                    cache.save(updatedRoom)
                                    updatedRoom
                                } else {
                                    room
                                }
                            }
                            currentState.copy(rooms = updatedRooms)
                        }
                        else -> currentState
                    }
                }
            } catch (e: Exception) {
                _state.value = TodoScreenState.Error(e.message ?: "Failed to edit todo")
            }
        }
    }
}
