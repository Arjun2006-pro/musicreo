// Same catalog, terms, result counts and hardware. Measures lookup only.
use reo::model::{App, Library, Song};
use std::{hint::black_box, time::Instant};
fn main() {
    let mut d = Library::default();
    for i in 0..20000 {
        let mut s = Song::default();
        s.title = format!("Track {i}");
        s.artist = format!("Artist {}", i % 173);
        s.album = format!("Volume {}", i / 10);
        s.uri = format!("content://benchmark/{i}");
        std::sync::Arc::make_mut(&mut d.songs).push(s);
    }
    let mut app = App::load(d);
    let terms = [
        "artist 73",
        "vol 444",
        "track 991",
        "no match",
        "15 volume 33",
    ];
    for indexed in [false, true] {
        let mut samples = vec![];
        for term in terms.iter().cycle().take(105) {
            let start = Instant::now();
            let count = if indexed {
                app.search(black_box(term))
            } else {
                let query = black_box(term).to_lowercase();
                let words: Vec<_> = query.split_whitespace().collect();
                app.data
                    .songs
                    .iter()
                    .filter(|s| {
                        let k = format!("{}\n{}\n{}", s.title, s.artist, s.album).to_lowercase();
                        words.iter().all(|word| k.contains(*word))
                    })
                    .count()
            };
            samples.push(start.elapsed().as_nanos());
            assert_eq!(black_box(count), app.search(term));
        }
        let times = &mut samples[5..];
        times.sort_unstable();
        println!(
            "indexed={indexed} median={} us p95={} us",
            times[49] / 1000,
            times[94] / 1000
        );
    }
}
