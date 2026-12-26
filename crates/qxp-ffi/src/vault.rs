//! The app vault of `qxp_core::appvault` for Kotlin. Plain state and page
//! bytes stay on the Rust side: the client seals what it exports and opens
//! what it loads, so the JVM heap only ever sees sealed records. The data
//! key crosses once per unlock when the platform key store wraps it.

use std::sync::Arc;

use qxp_core::appvault::{self, Vault, VaultError, KEY_LEN, VAULT_ID_LEN};
use qxp_core::client::message_store::readable_messages;
use qxp_core::model::ConversationId;
use zeroize::{Zeroize, Zeroizing};

use crate::QxpError;

#[derive(Debug, Clone, Copy, PartialEq, Eq, uniffi::Enum)]
pub enum VaultFault {
    UnknownFormat,
    NewerFormat,
    Truncated,
    Envelope,
    Tampered,
    WrongPassphrase,
    WeakPassphrase,
    Parameters,
    Random,
}

impl From<VaultError> for VaultFault {
    fn from(e: VaultError) -> Self {
        match e {
            VaultError::UnknownFormat => Self::UnknownFormat,
            VaultError::NewerFormat => Self::NewerFormat,
            VaultError::Truncated => Self::Truncated,
            VaultError::Envelope => Self::Envelope,
            VaultError::Tampered => Self::Tampered,
            VaultError::WrongPassphrase => Self::WrongPassphrase,
            VaultError::WeakPassphrase => Self::WeakPassphrase,
            VaultError::Parameters => Self::Parameters,
            VaultError::Random => Self::Random,
        }
    }
}

impl From<VaultError> for QxpError {
    fn from(e: VaultError) -> Self {
        Self::Vault { fault: e.into() }
    }
}

/// An unlocked vault (id and data key), held on the Rust side.
#[derive(uniffi::Object)]
pub struct VaultKey(pub(crate) Vault);

#[uniffi::export]
impl VaultKey {
    /// A new vault with a fresh id and data key.
    #[uniffi::constructor]
    pub fn create() -> Result<Arc<Self>, QxpError> {
        Ok(Arc::new(Self(Vault::create()?)))
    }

    /// The vault whose key the platform key store unwrapped. `key` is
    /// zeroed here; the caller zeroes its own copy.
    #[uniffi::constructor]
    pub fn from_parts(id: Vec<u8>, key: Vec<u8>) -> Result<Arc<Self>, QxpError> {
        let key = Zeroizing::new(key);
        let id: [u8; VAULT_ID_LEN] = id.try_into().map_err(|_| QxpError::Invalid)?;
        let key: [u8; KEY_LEN] = key.as_slice().try_into().map_err(|_| QxpError::Invalid)?;
        Ok(Arc::new(Self(Vault::from_parts(id, Zeroizing::new(key)))))
    }

    /// Opens a passphrase slot; `passphrase` (UTF-8) is zeroed here.
    #[uniffi::constructor]
    pub fn open_passphrase_slot(slot: Vec<u8>, passphrase: Vec<u8>) -> Result<Arc<Self>, QxpError> {
        let passphrase = Zeroizing::new(passphrase);
        Ok(Arc::new(Self(Vault::open_passphrase_slot(&slot, &passphrase)?)))
    }

    pub fn id(&self) -> Vec<u8> {
        self.0.id().to_vec()
    }

    /// The data key, for the platform key store to wrap and nothing else.
    pub fn export_key(&self) -> Vec<u8> {
        self.0.export_key().to_vec()
    }

    /// A slot that opens this vault with `passphrase` (UTF-8, zeroed here).
    pub fn seal_passphrase_slot(&self, passphrase: Vec<u8>) -> Result<Vec<u8>, QxpError> {
        let passphrase = Zeroizing::new(passphrase);
        Ok(self.0.seal_passphrase_slot(&passphrase)?)
    }

    /// Every text the pages still give, for an account whose state does not
    /// open. Pages this key does not open are left out, and messages that
    /// have disappeared since.
    pub fn readable_messages(&self, pages: Vec<SealedPage>) -> Vec<StoredText> {
        let now = crate::now_ms();
        pages
            .into_iter()
            .filter_map(|p| self.0.open_page(ConversationId::from_text(&p.conversation).ok()?, p.index, p.sealed.as_deref()?).ok())
            .flat_map(|blob| readable_messages(&blob, now))
            .map(|m| StoredText { conversation: m.conversation.to_text(), from_me: m.from_me, sent_at_ms: m.sent_at_ms, text: m.text })
            .collect()
    }
}

/// A message read without its account ([`VaultKey::readable_messages`]).
#[derive(uniffi::Record, Clone, Debug, PartialEq, Eq)]
pub struct StoredText {
    pub conversation: String,
    pub from_me: bool,
    pub sent_at_ms: u64,
    pub text: String,
}

/// What loading the pages did to them: records and pages, never which.
#[derive(uniffi::Record, Clone, Copy, Debug, PartialEq, Eq)]
pub struct StoreRepairs {
    /// Messages mended and kept.
    pub repaired: u32,
    /// Messages dropped: nothing could be made of them.
    pub lost_messages: u32,
    /// Pages that did not open; they stay in the vault as they are.
    pub unreadable_pages: u32,
    /// The app's own values (names, notes, settings) did not decode and are
    /// back to their defaults.
    pub settings_reset: bool,
}

/// True when the passphrase (UTF-8, zeroed here) may protect a new vault.
#[uniffi::export]
pub fn passphrase_acceptable(mut passphrase: Vec<u8>) -> bool {
    let ok = appvault::passphrase_acceptable(&passphrase);
    passphrase.zeroize();
    ok
}

/// A sealed message page and its place; `sealed` is `None` for a page the
/// core dropped, whose record must be deleted.
#[derive(uniffi::Record)]
pub struct SealedPage {
    pub conversation: String,
    pub index: u32,
    pub sealed: Option<Vec<u8>>,
}

/// What changed since the last call, sealed. Write the pages first and the
/// state after them, so a saved state never refers to messages its pages
/// do not hold.
#[derive(uniffi::Record)]
pub struct SealedChanges {
    pub pages: Vec<SealedPage>,
    /// Media cache blobs to write or delete, encrypted by the core; write
    /// them before the state too.
    pub media: Vec<crate::attachments::MediaBlobChange>,
    /// Present only when the state changed.
    pub state: Option<Vec<u8>>,
}
