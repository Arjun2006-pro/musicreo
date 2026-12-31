use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use std::collections::{BTreeMap, HashMap, HashSet};
use std::sync::Arc;
use std::time::{SystemTime, UNIX_EPOCH};

#[derive(Serialize, Deserialize, Default, Clone)]
#[serde(default)]
pub struct Song {
    pub uri: String,
    pub title: String,
    pub artist: String,
    pub album: String,
    pub ms: u64,
    #[serde(skip)]
    key: String,
    #[serde(skip)]
    by_artist: String,
}

impl Song {
    fn index(&mut self) {
        self.key = format!("{}\n{}\n{}", self.title, self.artist, self.album).to_lowercase();
        self.by_artist = self.artist.to_lowercase();
    }
}

#[derive(Default, Serialize, Deserialize, Clone)]
#[serde(default)]
pub struct Library {
    // Saving playback state can share the indexed catalog while audio continues.
    pub songs: Arc<Vec<Song>>,
    lyrics: HashMap<String, Arc<Vec<crate::lyrics::Cue>>>,
    pub favorites: HashSet<usize>,
    pub lists: BTreeMap<String, Vec<usize>>,
    pub original: Vec<usize>,
    pub queue: Vec<usize>,
    pub current: Option<usize>,
    pub shuffle: bool,
    pub repeat: u8,
    pub sort: u8,
    pub speed: u8,
}

#[derive(Default)]
pub struct App {
    pub data: Library,
    lookup: HashMap<String, usize>,
    ordered: Vec<usize>,
    visible: Vec<usize>,
    pub playing: bool,
    tab: String,
    list: String,
    query: String,
    pub dirty: bool,
    pub sleep_until: u64,
    notice: String,
    seed: u64,
}

pub fn now() -> u64 {
    SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .unwrap_or_default()
        .as_secs()
}

const RATES: [f32; 6] = [1., 1.25, 1.5, 1.75, 2., 0.75];

impl App {
    pub fn load(mut data: Library) -> Self {
        let count = data.songs.len();
        for ids in data
            .lists
            .values_mut()
            .chain([&mut data.original, &mut data.queue])
        {
            let mut seen = HashSet::new();
            ids.retain(|&id| id < count && seen.insert(id));
        }
        data.favorites.retain(|&id| id < count);
        data.current = data.current.filter(|id| data.queue.contains(id));
        data.repeat %= 3;
        data.sort %= 3;
        data.speed %= RATES.len() as u8;
        let mut app = Self {
            data,
            tab: "songs".into(),
            seed: now(),
            ..Self::default()
        };
        app.reindex();
        app
    }

    fn reindex(&mut self) {
        self.lookup.clear();
        for (i, song) in Arc::make_mut(&mut self.data.songs).iter_mut().enumerate() {
            self.lookup.insert(song.uri.clone(), i);
            song.index();
        }
        self.sort();
    }

    fn sort(&mut self) {
        self.ordered = (0..self.data.songs.len()).collect();
        let songs = &self.data.songs;
        match self.data.sort {
            0 => self.ordered.sort_unstable_by_key(|&i| (&songs[i].key, i)),
            1 => self
                .ordered
                .sort_unstable_by_key(|&i| (&songs[i].by_artist, &songs[i].key, i)),
            _ => self.ordered.reverse(),
        }
        self.filter();
    }

    pub fn search(&mut self, query: &str) -> usize {
        self.query = query.to_lowercase();
        self.filter();
        self.visible.len()
    }

    fn filter(&mut self) {
        self.visible.clear();
        let ids = match self.tab.as_str() {
            "queue" => &self.data.queue,
            "list" => match self.data.lists.get(&self.list) {
                Some(v) => v,
                None => return,
            },
            _ => &self.ordered,
        };
        let terms: Vec<_> = self.query.split_whitespace().collect();
        let liked = self.tab == "favorites";
        let data = &self.data;
        self.visible.extend(ids.iter().copied().filter(|i| {
            (!liked || data.favorites.contains(i))
                && terms.iter().all(|q| data.songs[*i].key.contains(*q))
        }));
    }

    fn song(&self, i: usize) -> Value {
        let Some(s) = self.data.songs.get(i) else {
            return Value::Null;
        };
        json!({"id":i, "uri":s.uri, "title":s.title, "artist":s.artist, "album":s.album,
               "ms":s.ms, "lyrics":self.data.lyrics.contains_key(&s.uri), "liked":self.data.favorites.contains(&i)})
    }

    pub fn row(&self, position: usize) -> Value {
        self.visible
            .get(position)
            .map_or(Value::Null, |&id| self.song(id))
    }

    pub fn state(&self, action: &str) -> Value {
        let d = &self.data;
        let title = match self.tab.as_str() {
            "favorites" => "Favorites",
            "queue" => "Play queue",
            "list" => &self.list,
            _ => "Your music",
        };
        json!({
            "query":self.query,"title":title,"tab":self.tab,"list":self.list,"count":self.visible.len(),
            "total":d.songs.len(),"queue":d.queue.len(),"playing":self.playing,
            "track":d.current.map(|i| self.song(i)), "shuffle":d.shuffle,"repeat":d.repeat,
            "rate":RATES[d.speed as usize],"sleep":self.sleep_until,
            "sort":(["Title","Artist","Newest"][d.sort as usize]),
            "action":action, "notice":self.notice, "dirty":self.dirty,
        })
    }

    fn import(&mut self, tracks: Vec<Song>) {
        let before = self.data.songs.len();
        let catalog = Arc::make_mut(&mut self.data.songs);
        for song in tracks {
            if !song.uri.starts_with("content://") || song.title.trim().is_empty() {
                continue;
            }
            if let Some(&i) = self.lookup.get(&song.uri) {
                catalog[i] = song;
            } else {
                self.lookup.insert(song.uri.clone(), catalog.len());
                catalog.push(song);
            }
        }
        self.dirty = true;
        self.tab = "songs".into();
        self.query.clear();
        self.reindex();
        self.notice = match self.data.songs.len() - before {
            0 if before == 0 => "No music found. Choose audio files to get started.".into(),
            0 => "Library is up to date".into(),
            1 => "Added 1 song".into(),
            n => format!("Added {n} songs"),
        };
    }

    fn reorder(&mut self) {
        let d = &mut self.data;
        d.queue.clone_from(&d.original);
        if d.shuffle && !d.queue.is_empty() {
            if let Some(i) = d
                .current
                .and_then(|id| d.queue.iter().position(|&x| x == id))
            {
                d.queue.swap(0, i);
            }
            let first = usize::from(d.current.is_some());
            for i in (first + 1..d.queue.len()).rev() {
                self.seed = self.seed.wrapping_mul(6364136223846793005).wrapping_add(1);
                let j = first + ((self.seed >> 32) as usize % (i + 1 - first));
                d.queue.swap(i, j);
            }
        }
        self.filter();
    }

    fn start(&mut self, id: usize) -> &'static str {
        self.data.current = Some(id);
        self.playing = true;
        self.dirty = true;
        "load"
    }

    fn step(&mut self, op: &str) -> &'static str {
        let Some(id) = self.data.current else {
            return "none";
        };
        if op == "ended" && self.data.repeat == 2 {
            return self.start(id);
        }
        let q = &self.data.queue;
        let Some(i) = q.iter().position(|&x| x == id) else {
            return "none";
        };
        if op == "ended" && i + 1 == q.len() && self.data.repeat == 0 {
            self.playing = false;
            return "stop";
        }
        let pos = if op == "prev" {
            (i + q.len() - 1) % q.len()
        } else {
            (i + 1) % q.len()
        };
        self.start(q[pos])
    }

    fn remove(&mut self, id: usize) -> &'static str {
        let d = &mut self.data;
        let removed = Arc::make_mut(&mut d.songs).remove(id);
        d.lyrics.remove(&removed.uri);
        let remap = |i: usize| {
            if i == id {
                None
            } else {
                Some(i - usize::from(i > id))
            }
        };
        for ids in d.lists.values_mut().chain([&mut d.queue, &mut d.original]) {
            *ids = ids.iter().copied().filter_map(remap).collect();
        }
        d.favorites = d.favorites.iter().copied().filter_map(remap).collect();
        let stop = d.current == Some(id);
        d.current = d.current.and_then(remap);
        self.dirty = true;
        self.reindex();
        if stop {
            self.playing = false;
            "stop"
        } else {
            "none"
        }
    }

    fn playlist(&mut self, op: &str, arg: &str) {
        let (id, name) = arg.split_once('\n').unwrap_or(("", arg));
        let name = name.trim();
        if name.is_empty() || name.chars().count() > 60 || name.contains('\n') {
            self.notice = "Choose a playlist name up to 60 characters".into();
            return;
        }
        if op == "deleteList" {
            self.data.lists.remove(name);
            self.tab = "songs".into();
            self.list.clear();
        } else {
            let ids = self.data.lists.entry(name.to_owned()).or_default();
            if let Some(id) = id
                .parse::<usize>()
                .ok()
                .filter(|&i| i < self.data.songs.len())
            {
                if op == "unlist" {
                    ids.retain(|&i| i != id);
                    self.notice = "Removed from playlist".into();
                } else if !ids.contains(&id) {
                    ids.push(id);
                    self.notice = format!("Added to {name}");
                } else {
                    self.notice = "Already in this playlist".into();
                }
            } else {
                self.list = name.to_owned();
                self.tab = "list".into();
                self.query.clear();
            }
        }
        self.dirty = true;
        self.filter();
    }

    pub fn dispatch(&mut self, op: &str, arg: &str) -> Value {
        self.notice.clear();
        let mut effect = "none";
        let id = arg
            .parse::<usize>()
            .ok()
            .filter(|&i| i < self.data.songs.len());
        match op {
            "attach" => {
                if let Some((uri, text)) = arg.split_once('\n') {
                    let cues = crate::lyrics::parse(text);
                    if cues.is_empty() || !self.lookup.contains_key(uri) {
                        self.notice = "Choose a UTF-8 .lrc file with timed lines".into();
                    } else {
                        self.data.lyrics.insert(uri.to_owned(), Arc::new(cues));
                        self.dirty = true;
                        self.notice = "Synced lyrics added".into();
                    }
                }
            }
            "lyric" => {
                let cues = self
                    .data
                    .current
                    .and_then(|i| self.data.songs.get(i))
                    .and_then(|song| self.data.lyrics.get(&song.uri));
                return cues.map_or_else(
                    || json!({}),
                    |v| crate::lyrics::at(v, arg.parse().unwrap_or(0)),
                );
            }
            "import" => match serde_json::from_str::<Vec<Song>>(arg) {
                Ok(songs) => self.import(songs),
                Err(_) => self.notice = "Could not read the selected songs".into(),
            },
            "tab" if matches!(arg, "songs" | "favorites" | "queue") => {
                self.tab = arg.to_string();
                self.list.clear();
                self.search("");
            }
            "search" => {
                self.search(arg);
            }
            "sort" => {
                self.data.sort = (self.data.sort + 1) % 3;
                self.sort();
                self.dirty = true;
            }
            "lists" => return json!({"names":self.data.lists.keys().collect::<Vec<_>>()}),
            "list" | "unlist" | "deleteList" => self.playlist(op, arg),
            "row" => return self.row(arg.parse().unwrap_or(usize::MAX)),
            "play" => {
                if let Some(i) = id.filter(|i| self.visible.contains(i)) {
                    if self.tab != "queue" {
                        self.data.original.clone_from(&self.visible);
                        self.data.current = Some(i);
                        self.reorder();
                    }
                    effect = self.start(i);
                }
            }
            "toggle" if self.playing => {
                self.playing = false;
                effect = "pause";
            }
            "pause" | "failed" => {
                self.playing = false;
                effect = if op == "failed" { "stop" } else { "pause" };
            }
            "toggle" | "resume" => {
                if self.data.current.is_some() {
                    self.playing = true;
                    effect = "resume";
                } else if let Some(&i) = self.visible.first() {
                    self.data.original.clone_from(&self.visible);
                    self.data.current = Some(i);
                    self.reorder();
                    effect = self.start(i);
                }
            }
            "next" | "prev" | "ended" => effect = self.step(op),
            "shuffle" => {
                self.data.shuffle = !self.data.shuffle;
                self.reorder();
                self.dirty = true;
            }
            "repeat" => {
                self.data.repeat = (self.data.repeat + 1) % 3;
                self.dirty = true;
            }
            "speed" => {
                self.data.speed = (self.data.speed + 1) % RATES.len() as u8;
                self.dirty = true;
                effect = "speed";
            }
            "sleep" => {
                let minutes = arg.parse::<u64>().unwrap_or(0).min(180);
                self.sleep_until = if minutes == 0 {
                    0
                } else {
                    now() + minutes * 60
                };
                self.notice = if minutes == 0 {
                    "Sleep timer off".into()
                } else {
                    format!("Pausing in {minutes} minutes")
                };
            }
            "alarm" if self.sleep_until > 0 && now() >= self.sleep_until => {
                self.sleep_until = 0;
                self.playing = false;
                effect = "pause";
            }
            "like" => {
                if let Some(i) = id {
                    if !self.data.favorites.insert(i) {
                        self.data.favorites.remove(&i);
                    }
                    self.dirty = true;
                    if self.tab == "favorites" {
                        self.filter();
                    }
                }
            }
            "remove" => {
                if let Some(i) = id {
                    effect = self.remove(i);
                }
            }
            "enqueue" => {
                if let Some(i) = id {
                    if self.data.current.is_none() && self.data.queue.is_empty() {
                        self.data.original.clone_from(&self.visible);
                        self.data.queue.clone_from(&self.visible);
                    }
                    let d = &mut self.data;
                    if d.current != Some(i) {
                        for ids in [&mut d.original, &mut d.queue] {
                            ids.retain(|&j| j != i);
                            let pos = d
                                .current
                                .and_then(|c| ids.iter().position(|&j| j == c))
                                .map_or(0, |p| p + 1);
                            ids.insert(pos, i);
                        }
                        self.notice = "Playing next".into();
                        self.filter();
                        self.dirty = true;
                    }
                }
            }
            _ => {}
        }
        self.state(effect)
    }
}
