//! TeX math laid out on the device: `qxp-richmath` (RaTeX,
//! bounded) for the Compose renderer. A pure function: no client, no I/O.

pub use qxp_richmath::{MathFont, MathItem, MathLayout, MathRefusal, PathStep};

#[uniffi::remote(Enum)]
pub enum MathFont {
    AmsRegular,
    CaligraphicRegular,
    FrakturRegular,
    FrakturBold,
    MainBold,
    MainBoldItalic,
    MainItalic,
    MainRegular,
    MathBoldItalic,
    MathItalic,
    SansSerifBold,
    SansSerifItalic,
    SansSerifRegular,
    ScriptRegular,
    Size1Regular,
    Size2Regular,
    Size3Regular,
    Size4Regular,
    TypewriterRegular,
}

#[uniffi::remote(Enum)]
pub enum PathStep {
    MoveTo { x: f64, y: f64 },
    LineTo { x: f64, y: f64 },
    CubicTo { x1: f64, y1: f64, x2: f64, y2: f64, x: f64, y: f64 },
    QuadTo { x1: f64, y1: f64, x: f64, y: f64 },
    Close,
}

#[uniffi::remote(Enum)]
pub enum MathItem {
    Glyph { x: f64, y: f64, scale: f64, font: MathFont, code: u32 },
    Line { x: f64, y: f64, width: f64, thickness: f64, dashed: bool },
    Rect { x: f64, y: f64, width: f64, height: f64 },
    Path { x: f64, y: f64, steps: Vec<PathStep>, fill: bool },
}

#[uniffi::remote(Record)]
pub struct MathLayout {
    pub items: Vec<MathItem>,
    pub width: f64,
    pub height: f64,
    pub depth: f64,
}

#[uniffi::remote(Enum)]
pub enum MathRefusal {
    TooLong,
    TooComplex,
    Unsupported,
}

/// A formula drawn, or why its source is shown instead.
#[derive(uniffi::Enum, Debug)]
pub enum MathOutcome {
    Drawn { layout: MathLayout },
    Refused { why: MathRefusal },
}

/// Lays out `tex` (without its `$` delimiters) in em units; `display` for
/// `$$…$$`. Bounded in input, nesting, expansion and output.
#[uniffi::export]
pub fn layout_math(tex: String, display: bool) -> MathOutcome {
    match qxp_richmath::layout_math(&tex, display) {
        Ok(layout) => MathOutcome::Drawn { layout },
        Err(why) => MathOutcome::Refused { why },
    }
}
