//! The self view of calls, with the names of the web client's core
//! API: hidden or not and its corner, kept with this device's state, never
//! synced and never sent. Persist the state after a change.

pub use qxp_core::client::call_prefs::{CallSelfView, SelfViewCorner};

use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum SelfViewCorner {
    TopStart,
    TopEnd,
    BottomStart,
    BottomEnd,
}

#[uniffi::remote(Record)]
pub struct CallSelfView {
    pub hidden: bool,
    pub corner: SelfViewCorner,
}

#[uniffi::export]
impl QxpClient {
    /// Shown in the bottom end corner until the user changes it.
    pub async fn call_self_view(&self) -> Result<CallSelfView, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.call_self_view()) })).await
    }

    pub async fn set_call_self_view(&self, view: CallSelfView) -> Result<CallSelfView, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                s.client.set_call_self_view(view);
                Ok(s.client.call_self_view())
            })
        })
        .await
    }
}
