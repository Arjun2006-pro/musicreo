//! Playback policy for the native Android service. Only numeric occurrence
//! keys cross JNI, so duplicate song IDs keep their own queue positions.
use jni::{
    objects::{JIntArray, JObject},
    sys::{jboolean, jintArray, jlong},
    JNIEnv,
};
use std::collections::HashMap;

fn stop_delay(removed: bool, required: bool, stop_on_clear: bool) -> i64 {
    match (removed, required, stop_on_clear) {
        (false, _, _) | (true, true, false) => -1,
        (true, _, true) => 0,
        // Allow a transient interruption to recover audio focus.
        (true, false, false) => 60_000,
    }
}

#[no_mangle]
pub extern "system" fn Java_com_metrolist_android_playback_RustPlayback_stopDelay(
    _: JNIEnv,
    _: JObject,
    removed: jboolean,
    required: jboolean,
    stop_on_clear: jboolean,
) -> jlong {
    stop_delay(removed != 0, required != 0, stop_on_clear != 0)
}

type Key = [i32; 3];

fn score(prev: Key, candidate: Key) -> u8 {
    if prev[0] == candidate[0] {
        return 4;
    }
    let same = |n: usize| prev[n] != 0 && prev[n] == candidate[n];
    2 * u8::from(same(1)) + u8::from(same(2))
}

// Schedule artist groups at evenly spaced intervals. A bounded lookahead
// separates repeated tracks and albums without rescanning the entire queue.
fn order(keys: &[Key], anchor: bool, mut seed: u64) -> Vec<i32> {
    let n = keys.len().saturating_sub(usize::from(anchor));
    let mut groups: Vec<Vec<usize>> = vec![];
    let mut ids = HashMap::new();
    for (i, [track, artist, _]) in keys[..n].iter().copied().enumerate() {
        let key = if artist == 0 { -track } else { artist };
        let index = *ids.entry(key).or_insert_with(|| {
            groups.push(vec![]);
            groups.len() - 1
        });
        groups[index].push(i);
    }
    let mut rand = || {
        seed = seed
            .wrapping_mul(6364136223846793005)
            .wrapping_add(1442695040888963407);
        (seed >> 32) as u32
    };
    let mut schedule = Vec::with_capacity(n);
    for mut group in groups {
        for i in (1..group.len()).rev() {
            group.swap(i, rand() as usize % (i + 1));
        }
        let phase = u64::from(rand());
        let count = group.len() as u64;
        for (slot, index) in group.into_iter().enumerate() {
            schedule.push(((((slot as u64) << 32) + phase) / count, index));
        }
    }
    schedule.sort_unstable();
    let mut prev = keys.get(n).copied();
    for i in 0..n {
        if let Some(last) = prev {
            let mut best = i;
            let mut penalty = score(last, keys[schedule[i].1]);
            if penalty != 0 {
                for (candidate, &(_, next)) in schedule.iter().enumerate().take(i + 17).skip(i + 1)
                {
                    let value = score(last, keys[next]);
                    if value < penalty {
                        best = candidate;
                        penalty = value;
                    }
                    if penalty == 0 {
                        break;
                    }
                }
            }
            schedule.swap(i, best);
        }
        prev = Some(keys[schedule[i].1]);
    }
    schedule
        .into_iter()
        .map(|(_, index)| index as i32)
        .collect()
}

#[no_mangle]
pub extern "system" fn Java_com_metrolist_android_playback_RustPlayback_shuffle(
    env: JNIEnv,
    _: JObject,
    input: JIntArray,
    anchor: jboolean,
    seed: jlong,
) -> jintArray {
    let result = (|| -> Option<_> {
        let len = env.get_array_length(&input).ok()? as usize;
        if !len.is_multiple_of(3) {
            return None;
        }
        let mut values = vec![0; len];
        env.get_int_array_region(&input, 0, &mut values).ok()?;
        if values.iter().any(|x| *x < 0) {
            return None;
        }
        let (keys, _) = values.as_chunks::<3>();
        let indices = order(keys, anchor != 0, seed as u64);
        let result = env.new_int_array(indices.len() as i32).ok()?;
        env.set_int_array_region(&result, 0, &indices).ok()?;
        Some(result.into_raw())
    })();
    result.unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;
    #[test]
    fn queue_contract_preserves_duplicate_occurrences_and_excludes_the_anchor() {
        let rows = [
            [1, 1, 1],
            [2, 2, 2],
            [1, 1, 1],
            [4, 3, 3],
            [5, 4, 3],
            [1, 1, 1],
        ];
        for seed in 0..128 {
            let mut indices = order(&rows, true, seed);
            assert_ne!(rows[indices[0] as usize][0], 1);
            indices.sort_unstable();
            assert_eq!(indices, [0, 1, 2, 3, 4]);
        }
    }
}
