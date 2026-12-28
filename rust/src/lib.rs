//! Local video/audio metrics, independent of all hardware control.

pub fn visible_duration(duration_ms: i64, minimum_minutes: i32) -> bool {
    duration_ms >= 0 && duration_ms >= i64::from(minimum_minutes.max(0)) * 60_000
}

fn luminance(pixel: i32) -> f64 {
    let p = pixel as u32;
    (0.2126 * ((p >> 16) & 255) as f64)
        + (0.7152 * ((p >> 8) & 255) as f64)
        + (0.0722 * (p & 255) as f64)
}

fn smooth(raw: f64, last: i32) -> i32 {
    (0.42 * raw.clamp(0.0, 100.0) + 0.58 * f64::from(last.clamp(0, 100)))
        .round() as i32
}

/// Relative frame-to-frame change, not person/pose recognition.
/// Subtract the global luminance shift to reduce simple exposure changes.
pub fn movement(previous: &[i32], current: &[i32], last: i32) -> i32 {
    if previous.len() != current.len() || previous.is_empty() { return 0; }
    let n = previous.len() as f64;
    let global_shift = previous.iter().zip(current)
        .map(|(&a, &b)| luminance(b) - luminance(a)).sum::<f64>() / n;
    let change = previous.iter().zip(current)
        .map(|(&a, &b)| ((luminance(b) - luminance(a) - global_shift).abs() - 3.0).max(0.0))
        .sum::<f64>() / n;
    smooth(change / 35.0 * 100.0, last)
}

#[derive(Default)]
pub struct AudioAnalysis {
    last_rms: f64,
    floor: f64,
    initialized: bool,
    level: i32,
    last_onset: Option<i64>,
    intervals: Vec<i64>,
    previous_time: i64,
}
impl AudioAnalysis {
    /// Android Visualizer sends unsigned PCM waveform samples (128 = silence).
    /// BPM is a rough estimate from envelope peaks, not a beat transcription.
    pub fn analyze(&mut self, waveform: &[u8], time_ms: i64) -> [i32; 3] {
        if waveform.is_empty() { return [0; 3]; }
        if self.initialized && (time_ms < self.previous_time || time_ms - self.previous_time > 2_000) {
            *self = Self::default();
        }
        let rms = (waveform.iter().map(|&x| ((f64::from(x) - 128.0) / 128.0).powi(2))
            .sum::<f64>() / waveform.len() as f64).sqrt();
        let db = 20.0 * rms.max(0.0001).log10();
        let raw_level = ((db + 55.0) * (100.0 / 55.0)).clamp(0.0, 100.0);
        self.level = smooth(raw_level, self.level);
        let rise = if self.initialized { (rms - self.last_rms).max(0.0) } else { 0.0 };
        if !self.initialized { self.floor = rms; self.initialized = true; }
        let since_onset = self.last_onset.map(|t| time_ms.saturating_sub(t)).unwrap_or(i64::MAX);
        if rise > 0.025 && rms > self.floor * 1.15 && since_onset >= 250 {
            if (300..=1200).contains(&since_onset) {
                self.intervals.push(since_onset);
                if self.intervals.len() > 8 { self.intervals.remove(0); }
            } else { self.intervals.clear(); }
            self.last_onset = Some(time_ms);
        }
        self.floor = self.floor * 0.95 + rms * 0.05;
        self.last_rms = rms;
        self.previous_time = time_ms;
        if self.last_onset.map_or(true, |t| time_ms - t > 2000) { self.intervals.clear(); }
        let bpm = if self.intervals.len() >= 4 {
            let mut sorted = self.intervals.clone(); sorted.sort_unstable();
            let med = sorted[sorted.len()/2];
            if sorted.iter().filter(|&&v| (v-med).abs() < med/5).count() >= sorted.len()-1 {
                (60_000.0 / med as f64).round() as i32
            } else { 0 }
        } else { 0 };
        [self.level, (rise * 600.0).clamp(0.0, 100.0).round() as i32, bpm]
    }
}

#[cfg(target_os = "android")]
mod android {
    use super::*;
    use jni::{JNIEnv, objects::{JClass, JIntArray, JByteArray}, sys::{jint, jlong, jboolean, jintArray}};
    use std::{ptr, sync::{Mutex, OnceLock}};
    static AUDIO: OnceLock<Mutex<AudioAnalysis>> = OnceLock::new();
    fn audio() -> &'static Mutex<AudioAnalysis> { AUDIO.get_or_init(|| Mutex::new(AudioAnalysis::default())) }
    #[no_mangle]
    pub extern "system" fn Java_se_danslab_RustCore_movement(env: JNIEnv, _: JClass, before: JIntArray, after: JIntArray, previous: jint) -> jint {
        let read = |arr: &JIntArray| -> Option<Vec<i32>> {
            let len = env.get_array_length(arr).ok()? as usize;
            if len > 16_384 { return None; }
            let mut data = vec![0; len];
            env.get_int_array_region(arr, 0, &mut data).ok()?;
            Some(data)
        };
        match (read(&before), read(&after)) {
            (Some(a), Some(b)) => movement(&a, &b, previous), _ => 0
        }
    }
    #[no_mangle]
    pub extern "system" fn Java_se_danslab_RustCore_audio(env: JNIEnv, _: JClass, frame: JByteArray, time: jlong) -> jintArray {
        let Ok(samples) = env.convert_byte_array(&frame) else { return ptr::null_mut(); };
        let Ok(mut state) = audio().lock() else { return ptr::null_mut(); };
        let result = state.analyze(&samples, time);
        let Ok(array) = env.new_int_array(3) else { return ptr::null_mut(); };
        if env.set_int_array_region(&array, 0, &result).is_err() { return ptr::null_mut(); }
        array.into_raw()
    }
    #[no_mangle]
    pub extern "system" fn Java_se_danslab_RustCore_resetAudio(_: JNIEnv, _: JClass) {
        if let Ok(mut state) = audio().lock() { *state = AudioAnalysis::default(); }
    }
    #[no_mangle]
    pub extern "system" fn Java_se_danslab_RustCore_visible(_: JNIEnv, _: JClass, duration: jlong, min: jint) -> jboolean {
        visible_duration(duration, min) as jboolean
    }
}
#[cfg(test)]
mod tests {
    use super::*;
    #[test] fn identical_and_exposure_shift() {
        let a = [0xff101010u32 as i32; 64];
        let b = [0xff505050u32 as i32; 64];
        assert_eq!(movement(&a, &a, 0), 0);
        assert_eq!(movement(&a, &b, 0), 0);
    }
    #[test] fn varying_pixels_detected() {
        let a = [0xff101010u32 as i32; 4];
        let b = [0xffffffffu32 as i32, a[0], a[0], a[0]];
        assert!(movement(&a, &b, 0) > 10);
        assert_eq!(movement(&[], &[], 0), 0);
    }
    #[test] fn quiet_audio() {
        let mut a = AudioAnalysis::default();
        assert_eq!(a.analyze(&[128; 128], 0), [0,0,0]);
        assert!(a.analyze(&[0; 128], 50)[0] > 0);
    }
    #[test] fn approximately_120_bpm() {
        let mut a = AudioAnalysis::default();
        let mut last = [0; 3];
        for i in 0..=50 {
            last = a.analyze(if i % 10 == 0 { &[220;64] } else { &[128;64] }, i * 50);
        }
        assert_eq!(last[2], 120);
    }
    #[test] fn filters_long_clips() {
        assert!(visible_duration(300_000, 5));
        assert!(!visible_duration(299_999, 5));
        assert!(!visible_duration(-1, 0));
    }
}
