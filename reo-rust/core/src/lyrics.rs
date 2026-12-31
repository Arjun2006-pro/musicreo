//! Timed text supplied by the listener. No network lookups.
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

#[derive(Clone, Serialize, Deserialize)]
pub struct Cue {
    at: u64,
    text: String,
}

fn timestamp(tag: &str) -> Option<u64> {
    let (minutes, rest) = tag.split_once(':')?;
    let (seconds, frac) = rest.split_once('.').unwrap_or((rest, ""));
    let minutes = minutes.parse::<u32>().ok()?;
    let seconds = seconds.parse::<u32>().ok()?;
    if seconds >= 60 || frac.len() > 3 || !frac.bytes().all(|c| c.is_ascii_digit()) {
        return None;
    }
    let ms = frac.parse::<u32>().unwrap_or(0) * 10_u32.pow(3 - frac.len() as u32);
    Some(u64::from(minutes) * 60000 + u64::from(seconds * 1000 + ms))
}

pub fn parse(input: &str) -> Vec<Cue> {
    let mut cues = Vec::new();
    let mut offset = 0_i32;
    let mut size = 0usize;
    for line in input.trim_start_matches('\u{feff}').lines() {
        let mut tail = line.trim();
        let mut tags = Vec::new();
        while let Some((tag, remaining)) = tail.strip_prefix('[').and_then(|s| s.split_once(']')) {
            if let Some(value) = tag.strip_prefix("offset:") {
                offset = value.trim().parse().unwrap_or(0);
            } else if let Some(at) = timestamp(tag) {
                tags.push(at);
            } else {
                break;
            }
            tail = remaining.trim_start();
        }
        for at in tags {
            size += tail.len();
            if cues.len() >= 5000 || size > 512 * 1024 {
                return vec![];
            }
            cues.push(Cue {
                at,
                text: tail.to_owned(),
            });
        }
    }
    for cue in &mut cues {
        cue.at = cue.at.saturating_add_signed(-i64::from(offset));
    }
    cues.sort_by_key(|cue| cue.at);
    cues
}

pub fn at(cues: &[Cue], ms: u64) -> Value {
    let end = cues.partition_point(|cue| cue.at <= ms);
    let text = |i: usize| cues.get(i).map_or("", |c| c.text.as_str());
    json!({"line":end,"previous":text(end.wrapping_sub(2)),"current":text(end.wrapping_sub(1)),"next":text(end)})
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn lrc_handles_offsets_duplicate_lines_and_seeking() {
        let cues=parse("\u{feff}[ar:Sample]\n[00:03][00:01.25]A\r\n[00:02.001]B\n[00:61]invalid\n[offset:+100]");
        assert_eq!(cues.len(), 3);
        assert_eq!(at(&cues, 1149)["current"], "");
        assert_eq!(at(&cues, 1150)["current"], "A");
        assert_eq!(at(&cues, 2900)["previous"], "B");
        assert_eq!(at(&cues, 1901)["next"], "A");
    }
}
