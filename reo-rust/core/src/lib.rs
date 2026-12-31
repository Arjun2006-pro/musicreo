pub mod catalog;
mod lyrics;
mod metadata;
pub mod model;
mod online;
mod playback;
use jni::{
    objects::{JClass, JString},
    sys::jstring,
    JNIEnv,
};
use model::{App, Library};
use serde_json::{json, Value};
use std::{
    fs,
    io::{self, Write},
    path::{Path, PathBuf},
    sync::{Mutex, OnceLock},
};

struct Session {
    app: App,
    file: PathBuf,
}

fn open(file: &Path) -> io::Result<Library> {
    match fs::read(file) {
        Ok(bytes) => Ok(serde_json::from_slice(&bytes)?),
        Err(e) if e.kind() == io::ErrorKind::NotFound => Ok(Library::default()),
        Err(e) => Err(e),
    }
}

fn store(file: &Path, data: &impl serde::Serialize) -> io::Result<()> {
    let tmp = file.with_extension("pending");
    let mut out = io::BufWriter::new(fs::File::create(&tmp)?);
    serde_json::to_writer(&mut out, data)?;
    out.flush()?;
    out.get_ref().sync_all()?;
    fs::rename(tmp, file)
}

// Android sends events through this single entry point. The service serializes
// open/save requests on its I/O executor; never hold the state lock during I/O.
fn command(op: &str, arg: &str) -> Value {
    match op {
        "catalog.plan" => {
            return serde_json::from_str(arg)
                .ok()
                .and_then(|a| catalog::plan(&a))
                .unwrap_or_else(|| json!({"error":"route"}))
        }
        "catalog.parse" => {
            return match catalog::parse(arg) {
                Ok(page) => json!(page),
                Err(kind) => json!({"error":kind}),
            }
        }
        "online" => return online::action(arg),
        _ => {}
    }
    static SESSION: OnceLock<Mutex<Session>> = OnceLock::new();
    if op == "open" && SESSION.get().is_none() {
        let path = PathBuf::from(arg);
        let Ok(data) = open(&path) else {
            return json!({"error":"Cannot open this library. The saved file has been left untouched."});
        };
        let _ = SESSION.set(Mutex::new(Session {
            app: App::load(data),
            file: path,
        }));
    }
    let Some(session) = SESSION.get() else {
        return json!({"error":"Library is not open"});
    };
    let mut s = session.lock().unwrap_or_else(|e| e.into_inner());
    if op == "save" {
        if s.app.dirty {
            s.app.dirty = false;
            let file = s.file.clone();
            let data = s.app.data.clone();
            drop(s);
            if store(&file, &data).is_err() {
                session.lock().unwrap_or_else(|e| e.into_inner()).app.dirty = true;
                return json!({"error":"Storage unavailable. Could not save your changes."});
            }
        }
        return json!({});
    }
    s.app.dispatch(op, arg)
}

#[no_mangle]
pub extern "system" fn Java_com_reomusic_rust_Core_call(
    mut env: JNIEnv,
    _class: JClass,
    op: JString,
    arg: JString,
) -> jstring {
    let result = (|| -> jni::errors::Result<_> {
        let op: String = env.get_string(&op)?.into();
        let arg: String = env.get_string(&arg)?.into();
        let out = command(&op, &arg).to_string();
        Ok(env.new_string(out)?.into_raw())
    })();
    result.unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;
    const BATCH: &str = r#"[{"title":"Moon River","artist":"Asha","uri":"content://audio/1"},{"title":"黄昏","artist":"Yuki","uri":"content://audio/2"},{"title":"Night","artist":"Asha","uri":"content://audio/3"}]"#;
    #[test]
    fn library_roundtrip_keeps_order_and_associations_after_removal() {
        let path = std::env::temp_dir().join(format!("reo-{}.json", std::process::id()));
        let mut app = App::load(Library::default());
        app.dispatch("import", BATCH);
        app.dispatch("like", "2");
        app.dispatch("attach", "content://audio/3\n[00:01.00]Cue");
        app.dispatch("list", "2\nSunset");
        app.dispatch("play", "2");
        app.dispatch("remove", "0");
        store(&path, &app.data).unwrap();
        let mut copy = App::load(open(&path).unwrap());
        fs::remove_file(path).unwrap();
        assert_eq!(copy.dispatch("list", "Sunset")["count"], 1);
        assert_eq!(copy.row(0)["title"], "Night");
        assert_eq!(copy.row(0)["liked"], true);
        assert_eq!(copy.state("")["track"]["uri"], "content://audio/3");
        assert_eq!(copy.dispatch("lyric", "1000")["current"], "Cue");
        assert!(!copy.playing);
    }

    #[test]
    fn import_deduplicates_and_preserves_unicode() {
        let mut app = App::default();
        app.dispatch("import", BATCH);
        app.dispatch("import", BATCH);
        assert_eq!(app.data.songs.len(), 3);
        assert_eq!(app.search("YuKi 黄"), 1);
        assert_eq!(app.row(0)["title"], "黄昏");
        assert_eq!(app.search("ASHA night"), 1);
        app.dispatch("play", "2");
        app.search("");
        assert_eq!(app.dispatch("ended", "")["action"], "stop");
    }

    #[test]
    fn saved_queue_stays_valid_during_shuffle_and_repeat() {
        let mut app = App::default();
        app.dispatch("import", BATCH);
        app.dispatch("play", "0");
        app.dispatch("shuffle", "");
        app.dispatch("enqueue", "2");
        assert_eq!(app.dispatch("next", "")["track"]["id"], 2);
        app.dispatch("repeat", "");
        app.dispatch("repeat", "");
        assert_eq!(app.dispatch("ended", "")["track"]["id"], 2);
        app.dispatch("remove", "2");
        assert!(!app.playing);
        assert_eq!(app.data.queue.len(), 2);
        assert!(app.data.queue.iter().all(|&i| i < 2));
    }
}
