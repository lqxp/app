//! Linking a new device to the account (household pairing). The device
//! that holds the account shows a code (`household_pair_start`); the new
//! device reads it (`household_pair_scan`), and both show the same short
//! code: the new device confirms it, the first one picks it among three.
//! Every step goes through single-use objects on the Poste, sealed to
//! the two devices.

use crate::{QxpClient, QxpError};

#[uniffi::export]
impl QxpClient {
    /// Device of the account: starts a pairing; returns the code the new
    /// device scans or types (at most three pairings in ten minutes).
    pub async fn household_pair_start(&self, name: String) -> Result<String, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.household_pair_start(&name)?) })).await
    }

    /// Device of the account: the three codes to offer once the new device
    /// answered; `None` before.
    pub async fn household_pair_codes(&self) -> Result<Option<Vec<String>>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.household_pair_codes().await?) })).await
    }

    /// Device of the account: the user picked code `index` (the one the new
    /// device shows); a wrong pick ends the pairing with `AuthFailed`.
    pub async fn household_pair_choose(&self, index: u32) -> Result<(), QxpError> {
        let index = usize::try_from(index).map_err(|_| QxpError::Invalid)?;
        self.call(move |s| Box::pin(async move { Ok(s.client.household_pair_choose(index).await?) })).await
    }

    /// Device of the account: the new device's household KeyPackage, once
    /// it wrote it.
    pub async fn household_pair_key_package(&self) -> Result<Option<Vec<u8>>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.household_pair_key_package().await?) })).await
    }

    /// Device of the account: hands the household group's Welcome over.
    pub async fn household_pair_welcome(&self, welcome: Vec<u8>) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.household_pair_welcome(&welcome).await?) })).await
    }

    /// New device: the code read from the other device's screen.
    pub async fn household_pair_scan(&self, code: String, name: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.household_pair_scan(&code, &name).await?) })).await
    }

    /// New device: the short code to compare, once the other device
    /// answered; `None` before.
    pub async fn household_pair_code(&self) -> Result<Option<String>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.household_pair_code().await?) })).await
    }

    /// New device: the user saw the same code on both screens.
    pub async fn household_pair_confirm(&self) -> Result<(), QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.household_pair_confirm()?) })).await
    }

    /// New device: true once it joined the account's household group.
    pub async fn household_pair_join(&self) -> Result<bool, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.household_pair_join().await?) })).await
    }

    /// Device of the account, after the pick: adds the new device to the
    /// household once its KeyPackage arrived and sends it the Welcome;
    /// false while waiting. `own_name` names this device in the list.
    pub async fn household_link_finish(&self, own_name: String) -> Result<bool, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.household_link_finish(&own_name).await?) })).await
    }

    /// New device, after confirming: true once it joined the household
    /// (it then lists itself and the device of the account).
    pub async fn household_link_joined(&self, own_name: String) -> Result<bool, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.household_link_joined(&own_name).await?) })).await
    }

    /// Device of the account: revokes device `id` (from `linked_devices`).
    /// `ForeignIdentity` on a device without the account's identity key,
    /// `Invalid` for this device, `NotFound` for an unknown one.
    pub async fn household_revoke(&self, id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.household_revoke(&id).await?) })).await
    }
}
