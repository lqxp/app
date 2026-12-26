//! The account as a whole: the encrypted backup on the server, blocked
//! contacts, the password and the deletion of the account.

use qxp_core::model::{BackupFreshness, RestoredBackupView, RestoredContact};
use zeroize::Zeroizing;

use crate::{utf8, QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum BackupFreshness {
    /// This device had seen this version: not rolled back.
    Verified,
    /// The newest version the transparency log shows.
    Logged,
    /// First read on this device with nothing logged: an older version
    /// cannot be told apart. The app says so.
    Unverifiable,
}

#[uniffi::remote(Record)]
pub struct RestoredContact {
    pub display_name: String,
    pub verified: bool,
}

#[uniffi::remote(Record)]
pub struct RestoredBackupView {
    pub version: u64,
    pub written_day: u32,
    pub display_name: String,
    pub contacts: Vec<RestoredContact>,
    pub identity_restored: bool,
    /// False: the words open the backup but are no longer the account's.
    pub words_valid: bool,
    pub freshness: BackupFreshness,
}

#[uniffi::export]
impl QxpClient {
    /// True once the recovery words were set or typed on this device: the
    /// background work then writes backups by itself.
    pub async fn backup_enabled(&self) -> Result<bool, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.backup_enabled()) })).await
    }

    /// Writes and logs a new backup now; returns its version.
    pub async fn backup_now(&self) -> Result<u64, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.backup_now().await?) })).await
    }

    /// Reads the backup of the recovery `words` (UTF-8, zeroed here) and
    /// applies it. `NotFound` without a backup.
    pub async fn restore_backup(&self, words: Vec<u8>) -> Result<RestoredBackupView, QxpError> {
        let words = Zeroizing::new(words);
        self.call(move |s| {
            Box::pin(async move {
                let restored = s.client.restore_backup(utf8(&words)?).await?;
                Ok(RestoredBackupView::from_restored(&restored))
            })
        })
        .await
    }

    pub async fn delete_backup(&self) -> Result<(), QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.delete_backup().await?) })).await
    }

    /// Nothing from a blocked contact is shown or notified.
    pub async fn block_contact(&self, contact_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.block(&contact_id)?) })).await
    }

    pub async fn unblock_contact(&self, contact_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.unblock(&contact_id)?) })).await
    }

    /// Removes the contact and the conversation from this account.
    pub async fn remove_contact(&self, contact_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.remove_contact(&contact_id)?) })).await
    }

    /// Both passwords UTF-8, zeroed here.
    pub async fn change_password(&self, current: Vec<u8>, next: Vec<u8>) -> Result<(), QxpError> {
        let current = Zeroizing::new(current);
        let next = Zeroizing::new(next);
        self.call(move |s| Box::pin(async move { Ok(s.client.change_password(utf8(&current)?, utf8(&next)?).await?) })).await
    }

    /// Deletes the account on the server after a fresh login with
    /// `password` (UTF-8, zeroed here), and its backup with it. The app
    /// then destroys the vault.
    pub async fn delete_account(&self, password: Vec<u8>) -> Result<(), QxpError> {
        let password = Zeroizing::new(password);
        self.call(move |s| Box::pin(async move { Ok(s.client.delete_account(utf8(&password)?).await?) })).await
    }
}

/// One of the account's own devices.
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct LinkedDevice {
    /// Opaque id, for [`QxpClient::household_revoke`].
    pub id: String,
    pub name: String,
    /// Days since 1970-01-01 UTC.
    pub added_day: u32,
    pub this_device: bool,
}

#[uniffi::export]
impl QxpClient {
    /// The account's devices, in the order they were added.
    pub async fn linked_devices(&self) -> Result<Vec<LinkedDevice>, QxpError> {
        self.call(|s| {
            Box::pin(async move {
                Ok(s.client
                    .household_devices()
                    .into_iter()
                    .map(|d| LinkedDevice { id: d.id, name: d.name, added_day: d.added_day.0, this_device: d.this_device })
                    .collect())
            })
        })
        .await
    }

    /// The messages of a 1:1 that came from another of the account's
    /// devices when this one was linked: they are among the messages, and
    /// the chat marks them with one line after the newest. `None` when
    /// none is kept.
    pub async fn imported_history(&self, contact_id: String) -> Result<Option<ImportedHistory>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let id = crate::messages::conversation(&contact_id)?;
                Ok(s.client.imported_history_view(id).map(|v| ImportedHistory { source: v.source, count: v.count, until_ms: v.until_ms }))
            })
        })
        .await
    }
}

/// The imported messages of a chat ([`QxpClient::imported_history`]).
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct ImportedHistory {
    /// Name of the device they came from.
    pub source: String,
    /// How many are still kept here.
    pub count: u32,
    /// Send time of the newest: the line goes after it.
    pub until_ms: u64,
}
