//! TeX math laid out on the device, for the apps' Compose renderer.
//!
//! The work is RaTeX's (parser and layout of KaTeX, ported to Rust). This
//! crate only bounds it: input size, nesting, macro expansion and output
//! size, and it never panics into the caller. The output is a display list
//! in em units; the app draws it with the bundled KaTeX fonts. Nothing here
//! reads a file, opens a socket or runs code from the message.

/// Longest TeX source laid out, in bytes.
pub const MAX_TEX_BYTES: usize = 2000;
/// Most drawing items in one formula.
pub const MAX_ITEMS: usize = 6000;
/// Widest or tallest formula, in em.
pub const MAX_EXTENT_EM: f64 = 400.0;

/// The KaTeX fonts a glyph can come from (the app bundles each one).
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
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

/// One step of a vector path, in em.
#[derive(Debug, Clone, Copy, PartialEq)]
pub enum PathStep {
    MoveTo { x: f64, y: f64 },
    LineTo { x: f64, y: f64 },
    CubicTo { x1: f64, y1: f64, x2: f64, y2: f64, x: f64, y: f64 },
    QuadTo { x1: f64, y1: f64, x: f64, y: f64 },
    Close,
}

/// One drawing item. Coordinates in em from the top-left corner; `y` of a
/// glyph is its baseline. Colours are not carried: the app draws everything
/// in the text colour of the bubble.
#[derive(Debug, Clone, PartialEq)]
pub enum MathItem {
    Glyph { x: f64, y: f64, scale: f64, font: MathFont, code: u32 },
    Line { x: f64, y: f64, width: f64, thickness: f64, dashed: bool },
    Rect { x: f64, y: f64, width: f64, height: f64 },
    Path { x: f64, y: f64, steps: Vec<PathStep>, fill: bool },
}

/// A laid-out formula: `height` above the baseline, `depth` below, in em.
#[derive(Debug, Clone, PartialEq)]
pub struct MathLayout {
    pub items: Vec<MathItem>,
    pub width: f64,
    pub height: f64,
    pub depth: f64,
}

/// Why a formula is shown as source instead.
#[derive(Debug, Clone, PartialEq, Eq)]
pub enum MathRefusal {
    /// Longer than [`MAX_TEX_BYTES`].
    TooLong,
    /// Nesting, macro expansion, output or extent over a limit.
    TooComplex,
    /// A command or construct this renderer does not draw (includes every
    /// command that would load or link something: `\href`, `\url`,
    /// `\includegraphics`, `\htmlClass`, ...).
    Unsupported,
}

/// Lays out `tex` (without its `$` delimiters); `display` for `$$…$$`.
pub fn layout_math(tex: &str, display: bool) -> Result<MathLayout, MathRefusal> {
    if tex.len() > MAX_TEX_BYTES {
        return Err(MathRefusal::TooLong);
    }
    // RaTeX bounds its own recursion (depth 32), macro expansion and layout
    // work, and reports them as errors; a panic inside it still must not
    // reach the app.
    std::panic::catch_unwind(|| layout_inner(tex, display)).unwrap_or(Err(MathRefusal::TooComplex))
}

/// Parse nodes that link, load or carry HTML: never drawn.
const REFUSED_NODES: [&str; 4] = ["href", "url", "html", "includegraphics"];
/// The same commands by name, refused before parsing, as KaTeX does with
/// `trust: false` on the web. RaTeX would expand `\htmlClass` and friends
/// to their content; refusing keeps both clients alike. (RaTeX has no
/// `\csname`, so a name cannot be built without being spelled out.)
const REFUSED_COMMANDS: [&str; 7] = ["href", "url", "includegraphics", "htmlClass", "htmlId", "htmlData", "htmlStyle"];

fn names_refused_command(tex: &str) -> bool {
    let mut rest = tex;
    while let Some(i) = rest.find('\\') {
        let after = &rest[i + 1..];
        let name_len = after.find(|c: char| !c.is_ascii_alphabetic()).unwrap_or(after.len());
        if REFUSED_COMMANDS.contains(&&after[..name_len]) {
            return true;
        }
        // Skip the escaped character too (`\\` is a line break, not a command).
        let skip = if name_len > 0 { name_len } else { after.chars().next().map_or(0, char::len_utf8) };
        rest = &after[skip..];
    }
    false
}

fn layout_inner(tex: &str, display: bool) -> Result<MathLayout, MathRefusal> {
    if names_refused_command(tex) {
        return Err(MathRefusal::Unsupported);
    }
    let nodes = ratex_parser::parse(tex).map_err(|e| refusal_of(&e.message))?;
    if has_refused_node(&nodes)? {
        return Err(MathRefusal::Unsupported);
    }
    let options = ratex_layout::LayoutOptions {
        style: if display { ratex_types::MathStyle::Display } else { ratex_types::MathStyle::Text },
        ..Default::default()
    };
    let root = ratex_layout::layout(&nodes, &options);
    ratex_layout::validate_layout(&root).map_err(|_| MathRefusal::TooComplex)?;
    let list = ratex_layout::to_display_list(&root);
    let extent_ok = |v: f64| v.is_finite() && v.abs() <= MAX_EXTENT_EM;
    if list.items.len() > MAX_ITEMS || ![list.width, list.height, list.depth].into_iter().all(extent_ok) {
        return Err(MathRefusal::TooComplex);
    }
    let items = list.items.into_iter().map(item).collect::<Result<Vec<_>, _>>()?;
    Ok(MathLayout { items, width: list.width, height: list.height, depth: list.depth })
}

/// RaTeX reports limits as messages; anything that is not a limit is a
/// construct we do not draw.
fn refusal_of(message: &str) -> MathRefusal {
    let m = message.to_ascii_lowercase();
    let limit = ["limit", "budget", "too many", "too deep", "exceed", "nest", "recursion"];
    if limit.iter().any(|w| m.contains(w)) {
        MathRefusal::TooComplex
    } else {
        MathRefusal::Unsupported
    }
}

fn has_refused_node(nodes: &[ratex_parser::ParseNode]) -> Result<bool, MathRefusal> {
    let tree = serde_json::to_value(nodes).map_err(|_| MathRefusal::Unsupported)?;
    let mut pending = vec![&tree];
    while let Some(v) = pending.pop() {
        match v {
            serde_json::Value::Array(a) => pending.extend(a),
            serde_json::Value::Object(o) => {
                if o.get("type").and_then(|t| t.as_str()).is_some_and(|t| REFUSED_NODES.contains(&t)) {
                    return Ok(true);
                }
                pending.extend(o.values());
            }
            _ => {}
        }
    }
    Ok(false)
}

fn font(name: &str) -> Result<MathFont, MathRefusal> {
    use MathFont::*;
    Ok(match name {
        "AMS-Regular" => AmsRegular,
        "Caligraphic-Regular" => CaligraphicRegular,
        "Fraktur-Regular" => FrakturRegular,
        "Fraktur-Bold" => FrakturBold,
        "Main-Bold" => MainBold,
        "Main-BoldItalic" => MainBoldItalic,
        "Main-Italic" => MainItalic,
        "Main-Regular" => MainRegular,
        "Math-BoldItalic" => MathBoldItalic,
        "Math-Italic" => MathItalic,
        "SansSerif-Bold" => SansSerifBold,
        "SansSerif-Italic" => SansSerifItalic,
        "SansSerif-Regular" => SansSerifRegular,
        "Script-Regular" => ScriptRegular,
        "Size1-Regular" => Size1Regular,
        "Size2-Regular" => Size2Regular,
        "Size3-Regular" => Size3Regular,
        "Size4-Regular" => Size4Regular,
        "Typewriter-Regular" => TypewriterRegular,
        // A glyph outside the KaTeX fonts (e.g. a CJK character): we bundle
        // no font for it, so the formula is shown as source.
        _ => return Err(MathRefusal::Unsupported),
    })
}

fn item(i: ratex_types::display_item::DisplayItem) -> Result<MathItem, MathRefusal> {
    use ratex_types::display_item::DisplayItem as D;
    use ratex_types::path_command::PathCommand as P;
    Ok(match i {
        D::GlyphPath { x, y, scale, font: f, char_code, .. } => MathItem::Glyph { x, y, scale, font: font(&f)?, code: char_code },
        D::Line { x, y, width, thickness, dashed, .. } => MathItem::Line { x, y, width, thickness, dashed },
        D::Rect { x, y, width, height, .. } => MathItem::Rect { x, y, width, height },
        D::Path { x, y, commands, fill, .. } => MathItem::Path {
            x,
            y,
            fill,
            steps: commands
                .into_iter()
                .map(|c| match c {
                    P::MoveTo { x, y } => PathStep::MoveTo { x, y },
                    P::LineTo { x, y } => PathStep::LineTo { x, y },
                    P::CubicTo { x1, y1, x2, y2, x, y } => PathStep::CubicTo { x1, y1, x2, y2, x, y },
                    P::QuadTo { x1, y1, x, y } => PathStep::QuadTo { x1, y1, x, y },
                    P::Close => PathStep::Close,
                })
                .collect(),
        },
    })
}
