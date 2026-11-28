//! Image helpers for the Maru app: Lanczos resizing and blending of the AI result
//! with a Lanczos upscale of the original. Pixels are RGBA, 8 bits per channel.

use std::f32::consts::PI;

const LANCZOS_A: f32 = 3.0;
const MAX_TEMP_BYTES: usize = 600 * 1024 * 1024;

struct Taps {
    first: usize,
    w: Vec<f32>,
}

fn lanczos(x: f32) -> f32 {
    if x == 0.0 {
        return 1.0;
    }
    if x.abs() >= LANCZOS_A {
        return 0.0;
    }
    let px = PI * x;
    LANCZOS_A * px.sin() * (px / LANCZOS_A).sin() / (px * px)
}

fn make_taps(src_len: usize, dst_len: usize) -> Vec<Taps> {
    let scale = src_len as f32 / dst_len as f32;
    let filter_scale = if scale > 1.0 { scale } else { 1.0 };
    let support = LANCZOS_A * filter_scale;
    let last_src = src_len as isize - 1;
    let mut out = Vec::with_capacity(dst_len);
    for i in 0..dst_len {
        let center = (i as f32 + 0.5) * scale - 0.5;
        let mut first = (center - support).floor() as isize + 1;
        let mut last = (center + support).floor() as isize;
        if first < 0 {
            first = 0;
        }
        if last > last_src {
            last = last_src;
        }
        if last < first {
            let nearest = center.round().max(0.0).min(last_src as f32) as isize;
            first = nearest;
            last = nearest;
        }
        let mut w = Vec::with_capacity((last - first + 1) as usize);
        let mut sum = 0.0f32;
        for j in first..=last {
            let v = lanczos((j as f32 - center) / filter_scale);
            w.push(v);
            sum += v;
        }
        if sum.abs() < 1e-6 {
            for v in w.iter_mut() {
                *v = 0.0;
            }
            let mid = w.len() / 2;
            w[mid] = 1.0;
        } else {
            for v in w.iter_mut() {
                *v /= sum;
            }
        }
        out.push(Taps { first: first as usize, w });
    }
    out
}

fn thread_count() -> usize {
    match std::thread::available_parallelism() {
        Ok(n) => n.get().max(1).min(8),
        Err(_) => 2,
    }
}

fn for_row_chunks<T, F>(data: &mut [T], row_len: usize, f: F)
where
    T: Send,
    F: Fn(usize, &mut [T]) + Sync,
{
    if row_len == 0 || data.is_empty() {
        return;
    }
    let rows = data.len() / row_len;
    if rows == 0 {
        return;
    }
    let threads = thread_count().min(rows);
    let per = (rows + threads - 1) / threads;
    std::thread::scope(|scope| {
        for (i, chunk) in data.chunks_mut(per * row_len).enumerate() {
            let f = &f;
            scope.spawn(move || f(i * per, chunk));
        }
    });
}

fn horizontal_pass(src: &[u8], sstride: usize, sh: usize, taps: &[Taps], dw: usize) -> Vec<f32> {
    let mut temp = vec![0.0f32; sh * dw * 3];
    for_row_chunks(&mut temp, dw * 3, |first_row, chunk| {
        for (r, row) in chunk.chunks_mut(dw * 3).enumerate() {
            let src_row = &src[(first_row + r) * sstride..];
            for (x, t) in taps.iter().enumerate() {
                let mut acc = [0.0f32; 3];
                for (k, w) in t.w.iter().enumerate() {
                    let p = (t.first + k) * 4;
                    acc[0] += *w * src_row[p] as f32;
                    acc[1] += *w * src_row[p + 1] as f32;
                    acc[2] += *w * src_row[p + 2] as f32;
                }
                let o = x * 3;
                row[o] = acc[0];
                row[o + 1] = acc[1];
                row[o + 2] = acc[2];
            }
        }
    });
    temp
}

fn to_byte(v: f32) -> u8 {
    let r = v + 0.5;
    if r <= 0.0 {
        0
    } else if r >= 255.0 {
        255
    } else {
        r as u8
    }
}

/// Resizes an RGBA image with a Lanczos-3 filter (area-aware when shrinking).
pub fn resize_rgba(
    src: &[u8],
    sw: usize,
    sh: usize,
    sstride: usize,
    dst: &mut [u8],
    dw: usize,
    dh: usize,
    dstride: usize,
) -> Result<(), i32> {
    if sw == 0 || sh == 0 || dw == 0 || dh == 0 {
        return Err(-3);
    }
    if sstride < sw * 4 || dstride < dw * 4 || src.len() < sstride * (sh - 1) + sw * 4 || dst.len() < dstride * (dh - 1) + dw * 4 {
        return Err(-3);
    }
    if sh * dw * 3 * 4 > MAX_TEMP_BYTES {
        return Err(-2);
    }
    let taps_h = make_taps(sw, dw);
    let taps_v = make_taps(sh, dh);
    let temp = horizontal_pass(src, sstride, sh, &taps_h, dw);
    let temp_ref = &temp;
    let taps_v_ref = &taps_v;
    for_row_chunks(&mut dst[..dstride * dh], dstride, |first_row, chunk| {
        for (r, row) in chunk.chunks_mut(dstride).enumerate() {
            let t = &taps_v_ref[first_row + r];
            for x in 0..dw {
                let mut acc = [0.0f32; 3];
                for (k, w) in t.w.iter().enumerate() {
                    let base = ((t.first + k) * dw + x) * 3;
                    acc[0] += *w * temp_ref[base];
                    acc[1] += *w * temp_ref[base + 1];
                    acc[2] += *w * temp_ref[base + 2];
                }
                let o = x * 4;
                row[o] = to_byte(acc[0]);
                row[o + 1] = to_byte(acc[1]);
                row[o + 2] = to_byte(acc[2]);
                row[o + 3] = 255;
            }
        }
    });
    Ok(())
}

/// Replaces `up` with `strength * up + (1 - strength) * lanczos_upscale(original)`.
pub fn blend_lanczos(
    original: &[u8],
    ow: usize,
    oh: usize,
    ostride: usize,
    up: &mut [u8],
    uw: usize,
    uh: usize,
    ustride: usize,
    strength: f32,
) -> Result<(), i32> {
    if ow == 0 || oh == 0 || uw == 0 || uh == 0 {
        return Err(-3);
    }
    if ostride < ow * 4 || ustride < uw * 4 || original.len() < ostride * (oh - 1) + ow * 4 || up.len() < ustride * (uh - 1) + uw * 4 {
        return Err(-3);
    }
    if oh * uw * 3 * 4 > MAX_TEMP_BYTES {
        return Err(-2);
    }
    let s = if strength < 0.0 {
        0.0
    } else if strength > 1.0 {
        1.0
    } else {
        strength
    };
    if s >= 1.0 {
        return Ok(());
    }
    let taps_h = make_taps(ow, uw);
    let taps_v = make_taps(oh, uh);
    let temp = horizontal_pass(original, ostride, oh, &taps_h, uw);
    let temp_ref = &temp;
    let taps_v_ref = &taps_v;
    for_row_chunks(&mut up[..ustride * uh], ustride, |first_row, chunk| {
        for (r, row) in chunk.chunks_mut(ustride).enumerate() {
            let t = &taps_v_ref[first_row + r];
            for x in 0..uw {
                let mut acc = [0.0f32; 3];
                for (k, w) in t.w.iter().enumerate() {
                    let base = ((t.first + k) * uw + x) * 3;
                    acc[0] += *w * temp_ref[base];
                    acc[1] += *w * temp_ref[base + 1];
                    acc[2] += *w * temp_ref[base + 2];
                }
                let o = x * 4;
                row[o] = to_byte(s * row[o] as f32 + (1.0 - s) * acc[0]);
                row[o + 1] = to_byte(s * row[o + 1] as f32 + (1.0 - s) * acc[1]);
                row[o + 2] = to_byte(s * row[o + 2] as f32 + (1.0 - s) * acc[2]);
            }
        }
    });
    Ok(())
}

#[cfg(target_os = "android")]
mod android {
    use super::{blend_lanczos, resize_rgba};
    use std::ffi::c_void;
    use std::panic::{catch_unwind, AssertUnwindSafe};

    #[repr(C)]
    struct BitmapInfo {
        width: u32,
        height: u32,
        stride: u32,
        format: i32,
        flags: u32,
    }

    const FORMAT_RGBA_8888: i32 = 1;

    #[link(name = "jnigraphics")]
    extern "C" {
        fn AndroidBitmap_getInfo(env: *mut c_void, bitmap: *mut c_void, info: *mut BitmapInfo) -> i32;
        fn AndroidBitmap_lockPixels(env: *mut c_void, bitmap: *mut c_void, addr: *mut *mut c_void) -> i32;
        fn AndroidBitmap_unlockPixels(env: *mut c_void, bitmap: *mut c_void) -> i32;
    }

    unsafe fn info_of(env: *mut c_void, bitmap: *mut c_void) -> Option<BitmapInfo> {
        let mut info = BitmapInfo { width: 0, height: 0, stride: 0, format: 0, flags: 0 };
        if AndroidBitmap_getInfo(env, bitmap, &mut info) != 0 || info.format != FORMAT_RGBA_8888 {
            return None;
        }
        Some(info)
    }

    unsafe fn lock(env: *mut c_void, bitmap: *mut c_void) -> Option<*mut u8> {
        let mut addr: *mut c_void = std::ptr::null_mut();
        if AndroidBitmap_lockPixels(env, bitmap, &mut addr) != 0 || addr.is_null() {
            return None;
        }
        Some(addr as *mut u8)
    }

    unsafe fn run(
        env: *mut c_void,
        first: *mut c_void,
        second: *mut c_void,
        job: impl FnOnce(&[u8], &BitmapInfo, &mut [u8], &BitmapInfo) -> Result<(), i32>,
    ) -> i32 {
        if env.is_null() || first.is_null() || second.is_null() {
            return -1;
        }
        let a = match info_of(env, first) {
            Some(i) => i,
            None => return -1,
        };
        let b = match info_of(env, second) {
            Some(i) => i,
            None => return -1,
        };
        let pa = match lock(env, first) {
            Some(p) => p,
            None => return -1,
        };
        let pb = match lock(env, second) {
            Some(p) => p,
            None => {
                AndroidBitmap_unlockPixels(env, first);
                return -1;
            }
        };
        let sa = std::slice::from_raw_parts(pa as *const u8, a.stride as usize * a.height as usize);
        let sb = std::slice::from_raw_parts_mut(pb, b.stride as usize * b.height as usize);
        let result = catch_unwind(AssertUnwindSafe(|| job(sa, &a, sb, &b)));
        AndroidBitmap_unlockPixels(env, second);
        AndroidBitmap_unlockPixels(env, first);
        match result {
            Ok(Ok(())) => 0,
            Ok(Err(code)) => code,
            Err(_) => -100,
        }
    }

    #[no_mangle]
    pub unsafe extern "system" fn Java_com_maru_upscaler_NativeImage_resizeNative(
        env: *mut c_void,
        _this: *mut c_void,
        src: *mut c_void,
        dst: *mut c_void,
    ) -> i32 {
        run(env, src, dst, |s, si, d, di| {
            resize_rgba(
                s,
                si.width as usize,
                si.height as usize,
                si.stride as usize,
                d,
                di.width as usize,
                di.height as usize,
                di.stride as usize,
            )
        })
    }

    #[no_mangle]
    pub unsafe extern "system" fn Java_com_maru_upscaler_NativeImage_blendNative(
        env: *mut c_void,
        _this: *mut c_void,
        original: *mut c_void,
        upscaled: *mut c_void,
        strength: f32,
    ) -> i32 {
        run(env, original, upscaled, |o, oi, u, ui| {
            blend_lanczos(
                o,
                oi.width as usize,
                oi.height as usize,
                oi.stride as usize,
                u,
                ui.width as usize,
                ui.height as usize,
                ui.stride as usize,
                strength,
            )
        })
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn solid(w: usize, h: usize, v: u8) -> Vec<u8> {
        let mut img = vec![0u8; w * h * 4];
        for px in img.chunks_mut(4) {
            px[0] = v;
            px[1] = v;
            px[2] = v;
            px[3] = 255;
        }
        img
    }

    fn gradient(w: usize, h: usize) -> Vec<u8> {
        let mut img = vec![0u8; w * h * 4];
        for y in 0..h {
            for x in 0..w {
                let o = (y * w + x) * 4;
                img[o] = (x * 255 / (w - 1).max(1)) as u8;
                img[o + 1] = (y * 255 / (h - 1).max(1)) as u8;
                img[o + 2] = 128;
                img[o + 3] = 255;
            }
        }
        img
    }

    #[test]
    fn taps_are_normalised() {
        for (s, d) in [(100usize, 37usize), (37, 100), (10, 10), (1, 5), (5, 1)] {
            for t in make_taps(s, d) {
                let sum: f32 = t.w.iter().sum();
                assert!((sum - 1.0).abs() < 1e-4, "sum {} for {}->{}", sum, s, d);
                assert!(t.first + t.w.len() <= s);
            }
        }
    }

    #[test]
    fn constant_image_stays_constant() {
        for (sw, sh, dw, dh) in [(16usize, 12usize, 5usize, 4usize), (7, 9, 28, 36), (10, 10, 10, 10)] {
            let src = solid(sw, sh, 120);
            let mut dst = vec![0u8; dw * dh * 4];
            resize_rgba(&src, sw, sh, sw * 4, &mut dst, dw, dh, dw * 4).unwrap();
            for px in dst.chunks(4) {
                assert!((px[0] as i32 - 120).abs() <= 1);
                assert_eq!(px[3], 255);
            }
        }
    }

    #[test]
    fn same_size_is_identity() {
        let src = gradient(20, 15);
        let mut dst = vec![0u8; 20 * 15 * 4];
        resize_rgba(&src, 20, 15, 20 * 4, &mut dst, 20, 15, 20 * 4).unwrap();
        for (a, b) in src.iter().zip(dst.iter()) {
            assert!((*a as i32 - *b as i32).abs() <= 1);
        }
    }

    #[test]
    fn strength_one_keeps_the_ai_result() {
        let orig = gradient(8, 6);
        let mut up = solid(32, 24, 200);
        let before = up.clone();
        blend_lanczos(&orig, 8, 6, 8 * 4, &mut up, 32, 24, 32 * 4, 1.0).unwrap();
        assert_eq!(up, before);
    }

    #[test]
    fn strength_zero_equals_lanczos() {
        let orig = gradient(8, 6);
        let mut up = solid(32, 24, 10);
        blend_lanczos(&orig, 8, 6, 8 * 4, &mut up, 32, 24, 32 * 4, 0.0).unwrap();
        let mut reference = vec![0u8; 32 * 24 * 4];
        resize_rgba(&orig, 8, 6, 8 * 4, &mut reference, 32, 24, 32 * 4).unwrap();
        for (a, b) in up.chunks(4).zip(reference.chunks(4)) {
            for c in 0..3 {
                assert!((a[c] as i32 - b[c] as i32).abs() <= 1);
            }
        }
    }

    #[test]
    fn half_strength_is_between() {
        let orig = solid(4, 4, 0);
        let mut up = solid(16, 16, 200);
        blend_lanczos(&orig, 4, 4, 16, &mut up, 16, 16, 64, 0.5).unwrap();
        for px in up.chunks(4) {
            assert!((px[0] as i32 - 100).abs() <= 2);
        }
    }

    #[test]
    fn bad_sizes_are_rejected() {
        let src = solid(4, 4, 0);
        let mut dst = vec![0u8; 16];
        assert!(resize_rgba(&src, 4, 4, 16, &mut dst, 0, 4, 16).is_err());
        assert!(resize_rgba(&src, 4, 4, 16, &mut dst, 4, 4, 16).is_err());
    }
}
