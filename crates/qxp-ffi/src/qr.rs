//! Safety-number QR codes: the text to show, the comparison of a scanned
//! one, and the module matrix the screens draw.

use qrcode::{Color, EcLevel, QrCode};
use qxp_core::model::{QrContent, QrVerification};

use crate::messages::conversation;
use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum QrVerification {
    /// Both keys match: the contact is now verified.
    Match,
    /// Different keys: nothing changed.
    Mismatch,
}

#[uniffi::remote(Enum)]
pub enum QrContent {
    /// An invitation link: pass it to `accept_invite`.
    Invite { link: String },
    /// A safety-number code: pass it to `verify_qr` in its conversation.
    SafetyNumber { version: u8 },
}

/// A QR code as `size` rows of `size` modules, row by row; true is dark.
#[derive(uniffi::Record, Debug)]
pub struct QrMatrix {
    pub size: u32,
    pub dark: Vec<bool>,
}

#[uniffi::export]
impl QxpClient {
    /// Text of this conversation's safety-number QR code.
    pub async fn safety_qr(&self, contact_id: String) -> Result<String, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let id = conversation(&contact_id)?;
                Ok(s.client.safety_qr(&id.to_text())?)
            })
        })
        .await
    }

    /// Compares a scanned safety-number code with this conversation; a
    /// match marks the contact verified.
    pub async fn verify_qr(&self, contact_id: String, scanned: String) -> Result<QrVerification, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let id = conversation(&contact_id)?;
                Ok(s.client.verify_qr(&id.to_text(), &scanned)?.into())
            })
        })
        .await
    }
}

/// What a scanned QR code holds; `Unsupported` for an unknown payload
/// version, `Invalid` for anything else.
#[uniffi::export]
pub fn qr_decode(text: String) -> Result<QrContent, QxpError> {
    Ok(QrContent::from_payload(qxp_core::qr::decode(&text)?))
}

/// Encodes `text` at error correction level M, as the web client does.
#[uniffi::export]
pub fn qr_matrix(text: String) -> Result<QrMatrix, QxpError> {
    let code = QrCode::with_error_correction_level(text.as_bytes(), EcLevel::M).map_err(|_| QxpError::Invalid)?;
    Ok(QrMatrix {
        size: u32::try_from(code.width()).map_err(|_| QxpError::Invalid)?,
        dark: code.to_colors().into_iter().map(|c| c == Color::Dark).collect(),
    })
}
