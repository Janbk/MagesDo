package org.mlm.mages.todo

import kotlinx.coroutines.flow.update
import org.mlm.mages.MatrixService
import org.mlm.mages.ui.viewmodel.BaseViewModel

class TodoViewModel(
    private val service: MatrixService,
) : BaseViewModel<TodoScreenState>(TodoScreenState.Loading) {

    init {
        loadTodoRooms()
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
                _state.value = TodoScreenState.Error(e.message ?: "Failed to load todo rooms")
            }
        }
    }

    private fun createTodoRoom(name: String, description: String?) {
        launch {
            try {
                service.port.createTodoRoom(name, description)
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
                _state.value = TodoScreenState.Error(e.message ?: "Failed to load todos")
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
                                    room.copy(todos = room.todos + listOf(newTodo))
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
                                    room.copy(
                                        todos = room.todos.map { todo ->
                                            if (todo.id == itemId) todo.copy(completed = completed) else todo
                                        }
                                    )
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
                                    room.copy(todos = room.todos.filter { it.id != itemId })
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
                                    room.copy(
                                        todos = room.todos.map { todo ->
                                            if (todo.id == itemId) todo.copy(text = newText) else todo
                                        }
                                    )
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
