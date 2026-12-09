use matrix_sdk::{
    Client as SdkClient,
    room::MessagesOptions,
    ruma::{
        OwnedRoomId, UserId,
        api::client::room::create_room,
        events::StateEventType,
        uint,
    },
};
use serde_json;
use std::time::UNIX_EPOCH;

use crate::{
    TodoDelete, TodoEdit, TodoItem, TodoListMetadata, TodoRoom, TodoToggle, FfiError,
};

/// Custom event types for todo lists
const TODO_LIST_METADATA: &str = "custom.todo.list";
const TODO_ITEM: &str = "custom.todo.item";
const TODO_TOGGLE: &str = "custom.todo.toggle";
const TODO_DELETE: &str = "custom.todo.delete";
const TODO_EDIT: &str = "custom.todo.edit";

fn parse_room_id(room_id: &str) -> Result<OwnedRoomId, FfiError> {
    OwnedRoomId::try_from(room_id).map_err(|e| FfiError::Msg(e.to_string()))
}

fn now_ms() -> u64 {
    std::time::SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_millis() as u64
}

/// Generate a unique todo ID
fn generate_todo_id() -> String {
    format!("todo_{}_{}", now_ms(), uuid::Uuid::new_v4())
}

/// Create a new todo list room with metadata
pub async fn create_todo_room(
    sdk: &SdkClient,
    name: String,
    description: Option<String>,
    user_id: &UserId,
) -> Result<String, FfiError> {
    let mut request = create_room::v3::Request::default();
    request.name = Some(name.clone());
    // Topic marker lets get_todo_rooms recognize the room immediately,
    // before the custom.todo.list state event has synced locally.
    request.topic = Some("#todo".to_string());
    let room = sdk.create_room(request).await?;
    let room_id = room.room_id().to_string();

    // Set todo list metadata as a room state event
    let metadata = TodoListMetadata {
        name,
        description,
        created_at_ms: now_ms(),
        created_by: user_id.to_string(),
        color: None,
        is_public: false,
    };

    room.send_state_event_raw(TODO_LIST_METADATA, "", serde_json::json!(metadata))
        .await?;

    Ok(room_id)
}

/// Get todo list metadata from room state
pub async fn get_todo_list_metadata(
    sdk: &SdkClient,
    room_id: &str,
) -> Result<Option<TodoListMetadata>, FfiError> {
    let room_id = parse_room_id(room_id)?;
    let room = sdk.get_room(&room_id).ok_or(FfiError::Msg("Room not found".into()))?;

    if let Some(raw) = room
        .get_state_event(StateEventType::from(TODO_LIST_METADATA), "")
        .await
        .ok()
        .flatten()
    {
        if let Ok(value) = serde_json::to_value(&raw) {
            if let Some(content) = value.get("content") {
                if let Ok(metadata) = serde_json::from_value::<TodoListMetadata>(content.clone()) {
                    return Ok(Some(metadata));
                }
            }
        }
    }

    Ok(None)
}

/// Add a new todo item to a room
pub async fn add_todo_item(
    sdk: &SdkClient,
    room_id: &str,
    text: String,
    user_id: &UserId,
) -> Result<TodoItem, FfiError> {
    let room_id = parse_room_id(room_id)?;
    let room = sdk.get_room(&room_id).ok_or(FfiError::Msg("Room not found".into()))?;

    let todo_item = TodoItem {
        id: generate_todo_id(),
        text,
        completed: false,
        created_at_ms: now_ms(),
        created_by: user_id.to_string(),
        due_date: None,
        priority: None,
        tags: None,
    };

    room.send_raw(TODO_ITEM, serde_json::json!(todo_item))
        .await?;

    Ok(todo_item)
}

/// Toggle todo item completion status
pub async fn toggle_todo_item(
    sdk: &SdkClient,
    room_id: &str,
    item_id: String,
    completed: bool,
    user_id: &UserId,
    original_event_id: Option<String>,
) -> Result<(), FfiError> {
    let room_id = parse_room_id(room_id)?;
    let room = sdk.get_room(&room_id).ok_or(FfiError::Msg("Room not found".into()))?;

    let mut content = serde_json::json!(TodoToggle {
        item_id,
        completed,
        toggled_at_ms: now_ms(),
        toggled_by: user_id.to_string(),
    });

    if let Some(event_id) = original_event_id {
        content["m.relates_to"] = serde_json::json!({
            "event_id": event_id,
            "rel_type": "m.reference",
        });
    }

    room.send_raw(TODO_TOGGLE, content).await?;

    Ok(())
}

/// Delete a todo item
pub async fn delete_todo_item(
    sdk: &SdkClient,
    room_id: &str,
    item_id: String,
    user_id: &UserId,
    original_event_id: Option<String>,
) -> Result<(), FfiError> {
    let room_id = parse_room_id(room_id)?;
    let room = sdk.get_room(&room_id).ok_or(FfiError::Msg("Room not found".into()))?;

    let mut content = serde_json::json!(TodoDelete {
        item_id,
        deleted_at_ms: now_ms(),
        deleted_by: user_id.to_string(),
    });

    if let Some(event_id) = original_event_id {
        content["m.relates_to"] = serde_json::json!({
            "event_id": event_id,
            "rel_type": "m.reference",
        });
    }

    room.send_raw(TODO_DELETE, content).await?;

    Ok(())
}

/// Edit a todo item
pub async fn edit_todo_item(
    sdk: &SdkClient,
    room_id: &str,
    item_id: String,
    new_text: String,
    user_id: &UserId,
    original_event_id: Option<String>,
) -> Result<(), FfiError> {
    let room_id = parse_room_id(room_id)?;
    let room = sdk.get_room(&room_id).ok_or(FfiError::Msg("Room not found".into()))?;

    let mut content = serde_json::json!(TodoEdit {
        item_id,
        text: new_text,
        edited_at_ms: now_ms(),
        edited_by: user_id.to_string(),
    });

    if let Some(event_id) = original_event_id {
        content["m.relates_to"] = serde_json::json!({
            "event_id": event_id,
            "rel_type": "m.replace",
        });
    }

    room.send_raw(TODO_EDIT, content).await?;

    Ok(())
}

/// Load all todo items from a room's timeline
pub async fn load_todo_items(
    sdk: &SdkClient,
    room_id: &str,
) -> Result<Vec<TodoItem>, FfiError> {
    let room_id = parse_room_id(room_id)?;
    let room = sdk.get_room(&room_id).ok_or(FfiError::Msg("Room not found".into()))?;

    let mut options = MessagesOptions::backward();
    options.limit = uint!(200);
    let messages = room.messages(options).await?;

    let mut items: std::collections::HashMap<String, TodoItem> = std::collections::HashMap::new();
    let mut deleted_items: std::collections::HashSet<String> = std::collections::HashSet::new();
    let mut edited_items: std::collections::HashMap<String, String> = std::collections::HashMap::new();
    let mut toggled_items: std::collections::HashMap<String, bool> = std::collections::HashMap::new();

    for event in messages.chunk {
        let raw = event.kind.raw();
        let (Ok(Some(event_type)), Ok(Some(content))) = (
            raw.get_field::<String>("type"),
            raw.get_field::<serde_json::Value>("content"),
        ) else {
            continue;
        };
        match event_type.as_str() {
            TODO_ITEM => {
                if let Ok(item) = serde_json::from_value::<TodoItem>(content) {
                    items.insert(item.id.clone(), item);
                }
            }
            TODO_TOGGLE => {
                if let Ok(toggle) = serde_json::from_value::<TodoToggle>(content) {
                    toggled_items.insert(toggle.item_id.clone(), toggle.completed);
                }
            }
            TODO_DELETE => {
                if let Ok(delete) = serde_json::from_value::<TodoDelete>(content) {
                    deleted_items.insert(delete.item_id.clone());
                }
            }
            TODO_EDIT => {
                if let Ok(edit) = serde_json::from_value::<TodoEdit>(content) {
                    edited_items.insert(edit.item_id.clone(), edit.text.clone());
                }
            }
            _ => {}
        }
    }

    let mut final_items: Vec<TodoItem> = items
        .into_values()
        .filter(|item| !deleted_items.contains(&item.id))
        .map(|mut item| {
            if let Some(text) = edited_items.get(&item.id) {
                item.text = text.clone();
            }
            if let Some(&completed) = toggled_items.get(&item.id) {
                item.completed = completed;
            }
            item
        })
        .collect();

    // Sort by creation time
    final_items.sort_by(|a, b| a.created_at_ms.cmp(&b.created_at_ms));

    Ok(final_items)
}

/// Load a todo room with its metadata and items
pub async fn load_todo_room(
    sdk: &SdkClient,
    room_id: &str,
) -> Result<TodoRoom, FfiError> {
    let room_id_owned = parse_room_id(room_id)?;
    let room = sdk
        .get_room(&room_id_owned)
        .ok_or(FfiError::Msg("Room not found".into()))?;

    let metadata = get_todo_list_metadata(sdk, room_id).await?;
    let todos = load_todo_items(sdk, room_id).await?;

    let room_name = room
        .display_name()
        .await
        .map(|d| d.to_string())
        .unwrap_or_else(|_| room_id.to_string());

    Ok(TodoRoom {
        room_id: room_id.to_string(),
        room_name,
        metadata,
        todos,
    })
}

/// Get all joined rooms that are todo list rooms
pub async fn get_todo_rooms(
    sdk: &SdkClient,
) -> Result<Vec<TodoRoom>, FfiError> {
    let joined_rooms = sdk.joined_rooms();
    let mut todo_rooms = Vec::new();

    for room in joined_rooms {
        let room_id = room.room_id().to_string();

        // A room counts as a todo list if it has the custom.todo.list metadata
        // event, or (fallback) its topic contains the "#todo" marker so that
        // rooms created manually in the room UI are picked up too.
        let has_metadata = matches!(
            get_todo_list_metadata(sdk, &room_id).await,
            Ok(Some(_))
        );
        let topic_marks_todo = room
            .topic()
            .map(|t| t.contains("#todo"))
            .unwrap_or(false);

        if has_metadata || topic_marks_todo {
            if let Ok(todo_room) = load_todo_room(sdk, &room_id).await {
                todo_rooms.push(todo_room);
            }
        }
    }

    Ok(todo_rooms)
}
