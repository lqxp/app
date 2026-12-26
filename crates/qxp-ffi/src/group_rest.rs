//! What added around groups, with the names of the web client's
//! core API: the preview of an invite link before joining, and the
//! account's own badges (the choice of which ones a group sees).

use qxp_core::model::GroupKind;

use crate::{QxpClient, QxpError};

/// What an invite link's group is, read from its card (one of its reads;
/// no use of the link is spent).
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct GroupLinkPreview {
    pub title: String,
    pub kind: GroupKind,
    /// An admin decides each request.
    pub approval: bool,
    /// Joins the link allows, 0 for unlimited.
    pub uses: u16,
    /// Last UTC day the link works (days since 1970-01-01).
    pub expires_day: u32,
}

#[uniffi::export]
impl QxpClient {
    /// The group of an invite link, without asking to join.
    pub async fn preview_group_link(&self, link: String) -> Result<GroupLinkPreview, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let p = s.client.preview_group_link(&link).await?;
                Ok(GroupLinkPreview { title: p.title, kind: p.kind, approval: p.approval, uses: p.uses, expires_day: p.expires_day.0 })
            })
        })
        .await
    }

    /// The account's badges, from the last login (seniority is not in it).
    pub async fn own_badges(&self) -> Result<Vec<String>, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.badges().to_vec()) })).await
    }
}
