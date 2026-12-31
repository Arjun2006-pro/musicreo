//! State for the streaming client. Android serializes mutations on a worker.
//! The disk format contains public metadata and user choices, never streams.
use crate::catalog::{self, Item};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::{
    collections::{BTreeMap, HashSet},
    fs, io,
    path::PathBuf,
    sync::{Mutex, OnceLock},
};

#[derive(Default, Serialize, Deserialize)]
#[serde(default)]
struct Collection {
    liked: Vec<Item>,
    saved: Vec<Item>,
    recent: Vec<Item>,
    searches: Vec<String>,
    lists: BTreeMap<String, Vec<Item>>,
    queue: Vec<Item>,
    current: usize,
    repeat: u8,
    shuffled: bool,
    #[serde(skip_serializing_if = "Vec::is_empty")]
    original: Vec<Item>,
}

fn front(list: &mut Vec<Item>, item: Item, limit: usize) {
    list.retain(|x| x.id != item.id);
    list.insert(0, item);
    list.truncate(limit)
}
fn toggle(list: &mut Vec<Item>, item: Item) {
    if let Some(i) = list.iter().position(|x| x.id == item.id) {
        list.remove(i);
    } else {
        list.insert(0, item)
    }
}
fn read_item(a: &Value) -> Option<Item> {
    let item: Item = serde_json::from_value(a.clone()).ok()?;
    if !catalog::valid(&item.id)
        || item.title.trim().is_empty()
        || item.title.len() > 4096
        || item.img.len() > 4096
    {
        return None;
    }
    if item.kind == "song" && !catalog::video(&item.id) {
        return None;
    }
    Some(item)
}
fn tracks(a: &Value) -> Vec<Item> {
    let mut ids = HashSet::new();
    a.as_array()
        .into_iter()
        .flatten()
        .filter_map(read_item)
        .filter(|i| i.kind == "song" && ids.insert(i.id.clone()))
        .take(500)
        .collect()
}
impl Collection {
    fn current_id(&self) -> &str {
        self.queue.get(self.current).map_or("", |x| &x.id)
    }
    fn move_to(&mut self, id: &str) {
        self.current = self
            .queue
            .iter()
            .position(|s| s.id == id)
            .unwrap_or_default();
    }
    fn shuffle(&mut self) {
        let id = self.current_id().to_owned();
        if self.shuffled {
            self.queue = std::mem::take(&mut self.original);
            self.move_to(&id);
        } else if !self.queue.is_empty() {
            self.original.clone_from(&self.queue);
            self.queue.swap(0, self.current);
            let mut seed = crate::model::now();
            for i in (2..self.queue.len()).rev() {
                seed = seed.wrapping_mul(6364136223846793005).wrapping_add(1);
                self.queue.swap(i, 1 + ((seed >> 32) as usize % i));
            }
            self.current = 0;
        } else {
            return;
        }
        self.shuffled = !self.shuffled;
    }
    fn apply(&mut self, a: &Value) -> Option<&'static str> {
        let op = a["op"].as_str()?;
        let item = || read_item(&a["item"]);
        let name = a["name"].as_str().unwrap_or_default().trim();
        match op {
            "init" => return Some("read"),
            "query" if !name.is_empty() && name.len() <= 1024 => {
                self.searches.retain(|s| s != name);
                self.searches.insert(0, name.to_owned());
                self.searches.truncate(25);
            }
            "clear_searches" => self.searches.clear(),
            "clear_recent" => self.recent.clear(),
            "like" => toggle(&mut self.liked, item()?),
            "save" => toggle(&mut self.saved, item()?),
            "create" | "add" | "remove" | "delete"
                if !name.is_empty() && name.chars().count() <= 70 =>
            {
                match op {
                    "delete" => {
                        self.lists.remove(name);
                    }
                    "create" => {
                        self.lists.entry(name.to_owned()).or_default();
                    }
                    "add" => {
                        let t = item()?;
                        let list = self.lists.entry(name.to_owned()).or_default();
                        if !list.iter().any(|s| s.id == t.id) {
                            list.push(t)
                        }
                    }
                    _ => {
                        let t = item()?;
                        self.lists.get_mut(name)?.retain(|s| s.id != t.id);
                    }
                }
            }
            "select" => {
                let t = item()?;
                if t.kind != "song" {
                    return None;
                }
                let mut q = tracks(&a["items"]);
                if !q.iter().any(|i| i.id == t.id) {
                    q.insert(0, t.clone());
                }
                self.queue = q;
                self.original.clear();
                self.shuffled = false;
                self.move_to(&t.id);
                if a["shuffle"] == true {
                    self.shuffle()
                }
                return Some("play");
            }
            "jump" => {
                let id = a["id"].as_str()?;
                self.current = self.queue.iter().position(|i| i.id == id)?;
                return Some("play");
            }
            "next" | "previous" | "ended" if !self.queue.is_empty() => {
                let n = self.queue.len();
                if op == "ended" && self.repeat == 0 && self.current + 1 >= n {
                    return Some("stop");
                }
                if op == "previous" {
                    self.current = (self.current + n - 1) % n
                } else if op != "ended" || self.repeat != 2 {
                    self.current = (self.current + 1) % n
                }
                return Some("play");
            }
            "playing" if a["id"] == self.current_id() => {
                let song = self.queue.get(self.current)?.clone();
                if self.recent.first().is_some_and(|s| s.id == song.id) {
                    return Some("read");
                }
                front(&mut self.recent, song, 80)
            }
            "radio" if a["id"] == self.current_id() => {
                let mut seen: HashSet<_> = self.queue.iter().map(|t| t.id.clone()).collect();
                let items = tracks(&a["items"]);
                for t in items {
                    if self.queue.len() >= 500 {
                        break;
                    }
                    if seen.insert(t.id.clone()) {
                        if self.shuffled {
                            self.original.push(t.clone())
                        }
                        self.queue.push(t)
                    }
                }
            }
            "enqueue" => {
                let t = item()?;
                let current = self.current_id().to_owned();
                if current == t.id {
                    return Some("read");
                }
                for list in [&mut self.queue, &mut self.original] {
                    if list.is_empty() && !self.shuffled {
                        continue;
                    }
                    list.retain(|s| s.id != t.id);
                    let pos = list
                        .iter()
                        .position(|x| x.id == current)
                        .map_or(0, |i| i + 1);
                    list.insert(pos, t.clone());
                }
                if self.queue.is_empty() {
                    self.queue.push(t)
                }
                self.move_to(&current)
            }
            "shuffle" => self.shuffle(),
            "repeat" => self.repeat = (self.repeat + 1) % 3,
            _ => return None,
        }
        Some("update")
    }
}

pub fn action(input: &str) -> Value {
    static LIB: OnceLock<Mutex<(PathBuf, Collection)>> = OnceLock::new();
    let Ok(a) = serde_json::from_str::<Value>(input) else {
        return json!({"error":"invalid"});
    };
    if a["op"] == "init" && LIB.get().is_none() {
        let Some(path) = a["file"].as_str() else {
            return json!({"error":"storage"});
        };
        let mut library: Collection = match fs::read(path) {
            Ok(bytes) => match serde_json::from_slice(&bytes) {
                Ok(value) => value,
                Err(_) => return json!({"error":"storage"}),
            },
            Err(e) if e.kind() == io::ErrorKind::NotFound => Collection::default(),
            _ => return json!({"error":"storage"}),
        };
        library.current = library.current.min(library.queue.len().saturating_sub(1));
        let _ = LIB.set(Mutex::new((path.into(), library)));
    }
    let Some(lib) = LIB.get() else {
        return json!({"error":"storage"});
    };
    let mut guard = lib.lock().unwrap_or_else(|e| e.into_inner());
    let (file, c) = &mut *guard;
    let Some(result) = c.apply(&a) else {
        return json!({"error":"invalid"});
    };
    let failed = !matches!(result, "read" | "stop") && crate::store(file, c).is_err();
    let mut state = json!({"action":result,"write_failed":failed,"current":c.current,"repeat":c.repeat,"shuffled":c.shuffled});
    // Avoid serializing every playlist during transport controls.
    let op = a["op"].as_str().unwrap_or_default();
    if matches!(op, "init" | "select" | "enqueue" | "radio" | "shuffle") {
        state["queue"] = json!(c.queue)
    }
    if matches!(op, "init" | "playing" | "clear_recent") {
        state["recent"] = json!(c.recent)
    }
    if matches!(op, "init" | "like") {
        state["liked"] = json!(c.liked)
    }
    if matches!(op, "init" | "save") {
        state["saved"] = json!(c.saved)
    }
    if matches!(op, "init" | "query" | "clear_searches") {
        state["searches"] = json!(c.searches)
    }
    if matches!(op, "init" | "create" | "add" | "remove" | "delete") {
        state["lists"] = json!(c.lists)
    }
    state
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn playback_and_lists_roundtrip_without_losing_the_active_track() {
        let mut c = Collection::default();
        let items = json!([{"kind":"song","id":"01234567890","title":"A"},{"kind":"song","id":"12345678901","title":"B"}]);
        c.apply(&json!({"op":"select","item":items[1],"items":items}))
            .unwrap();
        c.apply(&json!({"op":"add","item":items[1],"name":"मेरा संगीत"}))
            .unwrap();
        c.shuffle();
        let mut restored: Collection =
            serde_json::from_slice(&serde_json::to_vec(&c).unwrap()).unwrap();
        assert_eq!(restored.current_id(), restored.lists["मेरा संगीत"][0].id);
        restored.shuffle();
        assert_eq!(restored.current, 1);
        assert_eq!(restored.apply(&json!({"op":"ended"})), Some("stop"));
    }
}
