//! Parse an existing metadata response and serialize the display model. No I/O in the timed loop.
fn main() {
    for f in std::env::args().skip(1) {
        let data = std::fs::read_to_string(&f).unwrap();
        let mut samples = vec![];
        for _ in 0..35 {
            let start = std::time::Instant::now();
            let page = reo::catalog::parse(std::hint::black_box(&data)).unwrap();
            let serialized = serde_json::to_vec(&page).unwrap();
            samples.push(start.elapsed().as_micros());
            std::hint::black_box(serialized);
        }
        let times = &mut samples[5..];
        times.sort_unstable();
        println!(
            "{f} {} bytes median {} us p95 {} us",
            data.len(),
            times[14],
            times[28]
        );
    }
}
