//! The bounded math layout: ordinary formulas draw, hostile ones are refused
//! quickly and without a panic.
#![allow(clippy::unwrap_used, clippy::expect_used, clippy::panic)]
use std::time::{Duration, Instant};

use qxp_richmath::{layout_math, MathItem, MathRefusal, MAX_ITEMS, MAX_TEX_BYTES};

fn glyph_codes(tex: &str) -> Vec<u32> {
    let Ok(l) = layout_math(tex, false) else { return Vec::new() };
    l.items
        .iter()
        .filter_map(|i| match i {
            MathItem::Glyph { code, .. } => Some(*code),
            _ => None,
        })
        .collect()
}

/// Every refusal must come fast: the renderer runs while a chat scrolls.
fn refused_fast(tex: &str) -> MathRefusal {
    let start = Instant::now();
    let r = layout_math(tex, true);
    let took = start.elapsed();
    assert!(took < Duration::from_millis(1500), "{took:?} for {:.40}", tex);
    match r {
        Err(e) => e,
        Ok(l) => panic!("laid out {} items instead of refusing {:.60}", l.items.len(), tex),
    }
}

#[test]
fn a_fraction_draws_glyphs_and_a_bar() {
    let l = layout_math(r"\frac{a}{b}", false).expect("layout");
    assert!(l.width > 0.0 && l.height > 0.0 && l.depth > 0.0);
    assert!(l.items.iter().any(|i| matches!(i, MathItem::Line { .. } | MathItem::Rect { .. })));
    let codes = glyph_codes(r"\frac{a}{b}");
    assert!(codes.contains(&u32::from('a')) && codes.contains(&u32::from('b')));
}

#[test]
fn ordinary_formulas_lay_out() {
    for tex in [
        r"E = mc^2",
        r"\sum_{i=1}^{n} i = \frac{n(n+1)}{2}",
        r"\int_0^\infty e^{-x^2}\,dx = \frac{\sqrt{\pi}}{2}",
        r"\begin{pmatrix} a & b \\ c & d \end{pmatrix}",
        r"\left( \frac{1}{2} \right)",
        r"\alpha + \beta \le \gamma",
        r"\mathbb{R} \to \mathcal{F}",
        r"\text{si } x > 0",
        r"\sqrt[3]{x}",
    ] {
        let l = layout_math(tex, true).unwrap_or_else(|e| panic!("{tex} refused: {e:?}"));
        assert!(!l.items.is_empty(), "{tex}");
        assert!(l.items.len() <= MAX_ITEMS);
    }
}

#[test]
fn too_long_input_is_refused_before_parsing() {
    let tex = "x+".repeat(MAX_TEX_BYTES);
    assert_eq!(refused_fast(&tex), MathRefusal::TooLong);
}

#[test]
fn deep_nesting_is_refused() {
    for tex in [
        format!("{}x{}", "{".repeat(500), "}".repeat(500)),
        format!("{}x{}", r"\frac{".repeat(150), "}{1}".repeat(150)),
        format!("{}x{}", r"\sqrt{".repeat(200), "}".repeat(200)),
        format!("{}x{}", r"\left(".repeat(150), r"\right)".repeat(150)),
        "x^".repeat(400) + "x",
    ] {
        assert!(tex.len() <= MAX_TEX_BYTES, "the case must test nesting, not length");
        let r = refused_fast(&tex);
        assert!(matches!(r, MathRefusal::TooComplex | MathRefusal::Unsupported), "{r:?}");
    }
}

#[test]
fn macro_loops_and_bombs_are_refused() {
    for tex in [
        r"\def\a{\a\a}\a",
        r"\def\a{\a}\a",
        r"\newcommand{\a}{\a\a}\a",
        r"\def\a{xxxxxxxxxx}\def\b{\a\a\a\a\a\a\a\a\a\a}\def\c{\b\b\b\b\b\b\b\b\b\b}\def\d{\c\c\c\c\c\c\c\c\c\c}\def\e{\d\d\d\d\d\d\d\d\d\d}\e",
        r"\gdef\x{\x x}\x",
    ] {
        let r = refused_fast(tex);
        assert!(matches!(r, MathRefusal::TooComplex | MathRefusal::Unsupported), "{tex}: {r:?}");
    }
}

#[test]
fn commands_that_link_or_load_are_refused() {
    for tex in [
        r"\href{https://evil.example}{x}",
        r"\url{https://evil.example}",
        r"\includegraphics{https://evil.example/a.png}",
        r"\htmlClass{x}{y}",
        r"\htmlId{x}{y}",
        r"\htmlData{a=b}{y}",
        r"\htmlStyle{background:url(https://evil.example)}{y}",
        r"\input{/etc/passwd}",
        r"\write18{rm -rf /}",
        r"\notacommand{x}",
        r"x + \htmlClass{a}{b} + y",
        "\\é\\href{a}{b}",
    ] {
        assert_eq!(refused_fast(tex), MathRefusal::Unsupported, "{tex}");
    }
}

#[test]
fn huge_sizes_are_refused() {
    for tex in [
        r"\rule{100000em}{1em}",
        r"\kern100000em x",
        r"\hspace{100000em}x",
        &"\\Huge x".repeat(150),
        &format!(r"\begin{{matrix}}{}\end{{matrix}}", "x \\\\ ".repeat(400)),
    ] {
        let r = refused_fast(tex);
        assert!(matches!(r, MathRefusal::TooComplex | MathRefusal::Unsupported | MathRefusal::TooLong), "{tex:.40}: {r:?}");
    }
}

#[test]
fn many_glyphs_are_refused_by_the_output_limit() {
    // Under the byte limit, but each \sum expands to many items in a big matrix.
    let row = r"\sum\int\prod&".repeat(30);
    let tex = format!(r"\begin{{matrix}}{}\end{{matrix}}", format!("{row}\\\\").repeat(4));
    assert!(tex.len() <= MAX_TEX_BYTES);
    let r = layout_math(&tex, true);
    if let Ok(l) = r {
        assert!(l.items.len() <= MAX_ITEMS);
    }
}

#[test]
fn unicode_tricks_never_panic() {
    for tex in [
        "\u{202e}x+y\u{202c}",
        "x\u{200b}y\u{feff}",
        "\u{0301}\u{0301}\u{0301}",
        "𝑥 + 𝑦 = 💥",
        "\\\u{0000}",
        "\\é\\é",
        "x^{\u{10FFFF}}",
        "\\text{\u{202e}gnp.exe}",
        "\\",
        "{",
        "}",
        "$",
        "&",
        "#1",
        "^^",
        "\\begin{array}{",
        "\\end{matrix}",
    ] {
        let _ = layout_math(tex, false);
        let _ = layout_math(tex, true);
    }
}

#[test]
fn every_coordinate_is_finite() {
    let l = layout_math(r"\sqrt{\frac{\int_0^1 x\,dx}{\left[\sum_k k\right]}}", true).expect("layout");
    for i in &l.items {
        let ok = match i {
            MathItem::Glyph { x, y, scale, .. } => x.is_finite() && y.is_finite() && scale.is_finite(),
            MathItem::Line { x, y, width, thickness, .. } => [x, y, width, thickness].iter().all(|v| v.is_finite()),
            MathItem::Rect { x, y, width, height } => [x, y, width, height].iter().all(|v| v.is_finite()),
            MathItem::Path { x, y, .. } => x.is_finite() && y.is_finite(),
        };
        assert!(ok, "{i:?}");
    }
}

/// The hostile TeX shared with the web and Kotlin tests (math-hostile-vectors.json).
#[test]
fn shared_hostile_vectors_are_refused() {
    let doc: serde_json::Value = serde_json::from_str(include_str!("math-hostile-vectors.json")).unwrap();
    for case in doc["cases"].as_array().unwrap() {
        let tex = case["tex"].as_str().unwrap();
        let got = refused_fast(tex);
        let want = match case["want"].as_str().unwrap() {
            "unsupported" => Some(MathRefusal::Unsupported),
            "tooLong" => Some(MathRefusal::TooLong),
            "tooComplex" => Some(MathRefusal::TooComplex),
            _ => None,
        };
        if let Some(w) = want {
            assert_eq!(got, w, "{tex:.60}");
        }
    }
}
