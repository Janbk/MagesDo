package org.mlm.mages.todo

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.update
import org.mlm.mages.MatrixService
import org.mlm.mages.ui.viewmodel.BaseViewModel

class TodoViewModel(
    private val service: MatrixService,
) : BaseViewModel<TodoScreenState>(TodoScreenState.Loading) {
    
    private val cache = TodoCache()
    
    // Auto-refresh job
    private var autoRefreshJob = launch {
        startAutoRefresh()
    }

    init {
        loadTodoRooms()
    }

    /// Start auto-refresh for todo rooms (polling every 30 seconds)
    private suspend fun startAutoRefresh() {
        while (true) {
            delay(30000) // 30 seconds
            loadTodoRooms()
        }
    }

    override fun onCleared() {
        autoRefreshJob.cancel()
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
                        selectedRoom = selectedRoom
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
                    selectedRoom = selectedRoom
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
                                selectedRoom = room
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
                                    selectedRoom = cachedRoom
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
