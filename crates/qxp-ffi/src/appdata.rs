//! What the app keeps for itself beside the core state: the values of the
//! settings rows the core has no field for, and per conversation the name
//! the user gave the contact, a note, the chat's look and the read mark.
//! It travels inside the sealed vault state, in an envelope field of its
//! own, so it is encrypted like the rest and never touches the disk in
//! clear.
//!
//! Format: version byte 1, then the JSON of [`AppData`]. A later version
//! adds a decoder beside this one.

use serde::{Deserialize, Serialize};

use crate::QxpError;

/// Envelope tag of the app data. Tags 1 to 3 are the core's own
/// (`qxp_core::appvault`); this one is taken by the apps and must never be
/// given another meaning.
pub(crate) const TAG_APP_DATA: u16 = 0x4101;
const FORMAT: u8 = 1;

const MAX_ROWS: usize = 1024;
const MAX_ROW_ID_BYTES: usize = 32;
const MAX_CHATS: usize = 10_000;
const MAX_NAME_BYTES: usize = 256;
const MAX_NOTE_BYTES: usize = 8 * 1024;
const MAX_THEME_BYTES: usize = 4096;
/// Bound of the encoded record, checked before it is sealed or parsed.
const MAX_BYTES: usize = 4 * 1024 * 1024;

/// One settings row: its catalogue id and the chosen switch, choice or stop.
#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq)]
pub struct RowValue {
    pub id: String,
    pub value: i32,
}

/// The app's own values for one conversation.
#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq, Default)]
pub struct ChatValues {
    pub contact_id: String,
    /// The name the user gave the contact on this account.
    pub local_name: Option<String>,
    pub note: Option<String>,
    /// The chat's look, in the theme file format.
    pub theme: Option<String>,
    /// Messages received up to this time were read here.
    pub read_up_to_ms: Option<u64>,
    /// Values of the conversation's own settings rows.
    pub rows: Vec<RowValue>,
}

#[derive(uniffi::Record, Serialize, Deserialize, Clone, Debug, PartialEq, Eq, Default)]
pub struct AppData {
    pub rows: Vec<RowValue>,
    pub chats: Vec<ChatValues>,
}

fn rows_valid(rows: &[RowValue]) -> bool {
    rows.len() <= MAX_ROWS && rows.iter().all(|r| !r.id.is_empty() && r.id.len() <= MAX_ROW_ID_BYTES)
}

fn optional_within(text: Option<&String>, max: usize) -> bool {
    text.is_none_or(|t| t.len() <= max)
}

impl AppData {
    fn valid(&self) -> bool {
        rows_valid(&self.rows)
            && self.chats.len() <= MAX_CHATS
            && self.chats.iter().all(|c| {
                !c.contact_id.is_empty()
                    && c.contact_id.len() <= MAX_ROW_ID_BYTES * 2
                    && optional_within(c.local_name.as_ref(), MAX_NAME_BYTES)
                    && optional_within(c.note.as_ref(), MAX_NOTE_BYTES)
                    && optional_within(c.theme.as_ref(), MAX_THEME_BYTES)
                    && rows_valid(&c.rows)
            })
    }

    pub(crate) fn encode(&self) -> Result<Vec<u8>, QxpError> {
        if !self.valid() {
            return Err(QxpError::Invalid);
        }
        let mut out = vec![FORMAT];
        serde_json::to_writer(&mut out, self).map_err(|_| QxpError::Invalid)?;
        if out.len() > MAX_BYTES {
            return Err(QxpError::Invalid);
        }
        Ok(out)
    }

    /// A record that does not decode is damage, like any sealed record that
    /// opened but does not parse; a newer format needs a newer app.
    pub(crate) fn decode(bytes: &[u8]) -> Result<Self, QxpError> {
        match bytes.split_first() {
            Some((&FORMAT, json)) if bytes.len() <= MAX_BYTES => {
                let data: Self = serde_json::from_slice(json).map_err(|_| QxpError::StateCorrupted)?;
                if data.valid() {
                    Ok(data)
                } else {
                    Err(QxpError::StateCorrupted)
                }
            }
            Some((&format, _)) if format > FORMAT => Err(QxpError::Unsupported),
            _ => Err(QxpError::StateCorrupted),
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    /// Bytes written by format 1; they must keep decoding to the same value.
    const FORMAT_1: &[u8] = b"\x01{\"rows\":[{\"id\":\"AP06\",\"value\":1}],\"chats\":[{\"contact_id\":\"c1\",\"local_name\":\"Bobby\",\
\"note\":null,\"theme\":null,\"read_up_to_ms\":1767225600000,\"rows\":[{\"id\":\"CV10\",\"value\":0}]}]}";

    fn sample() -> AppData {
        AppData {
            rows: vec![RowValue { id: "AP06".into(), value: 1 }],
            chats: vec![ChatValues {
                contact_id: "c1".into(),
                local_name: Some("Bobby".into()),
                read_up_to_ms: Some(1_767_225_600_000),
                rows: vec![RowValue { id: "CV10".into(), value: 0 }],
                ..ChatValues::default()
            }],
        }
    }

    #[test]
    fn format_1_bytes_still_decode() {
        assert_eq!(AppData::decode(FORMAT_1).unwrap(), sample());
        assert_eq!(sample().encode().unwrap(), FORMAT_1);
    }

    #[test]
    fn bounds_and_damage_are_refused() {
        let mut long = sample();
        long.chats[0].note = Some("x".repeat(MAX_NOTE_BYTES + 1));
        assert!(matches!(long.encode(), Err(QxpError::Invalid)));
        let mut empty_id = sample();
        empty_id.rows[0].id.clear();
        assert!(matches!(empty_id.encode(), Err(QxpError::Invalid)));
        assert!(matches!(AppData::decode(b""), Err(QxpError::StateCorrupted)));
        assert!(matches!(AppData::decode(b"\x01{"), Err(QxpError::StateCorrupted)));
        assert!(matches!(AppData::decode(b"\x02{}"), Err(QxpError::Unsupported)));
        assert!(matches!(AppData::decode(b"\x00{}"), Err(QxpError::StateCorrupted)));
    }
}
