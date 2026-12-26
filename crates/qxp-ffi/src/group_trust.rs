//! Group members beyond the roster, with the names of the web client's
//! core API: names the admin log keeps after a member left, per-group
//! verification (safety number and words with one member, a mark on this
//! device) and the badges shown to a group. `GroupMember::verified` and
//! `GroupMember::badges` carry the state; a received badge raises
//! `GroupChanged`.

use crate::messages::{conversation, member};
use crate::{QxpClient, QxpError};

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct GroupLogName {
    pub member: String,
    pub name: String,
}

/// The member-list fingerprint of a group and the epoch it was read in.
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct MemberListFingerprint {
    pub words: Vec<String>,
    pub epoch: u64,
}

#[uniffi::export]
impl QxpClient {
    /// Names of the members and of former members the admin log names.
    pub async fn group_log_names(&self, contact_id: String) -> Result<Vec<GroupLogName>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                Ok(s.client
                    .group_log_names(conversation(&contact_id)?)?
                    .into_iter()
                    .map(|(m, name)| GroupLogName { member: m.0.to_text(), name })
                    .collect())
            })
        })
        .await
    }

    /// The safety number shared with a group member.
    pub async fn group_member_safety_number(&self, contact_id: String, member_id: String) -> Result<String, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.group_member_safety_number(conversation(&contact_id)?, member(&member_id)?)?) }))
            .await
    }

    /// The same safety number as 8 words, 4 per side.
    pub async fn group_member_safety_words(&self, contact_id: String, member_id: String) -> Result<Vec<String>, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.group_member_safety_words(conversation(&contact_id)?, member(&member_id)?)?) }))
            .await
    }

    /// Words of the group's member list in the current epoch, compared
    /// out of band: same words, same devices of the same members.
    pub async fn group_member_list_fingerprint(&self, contact_id: String) -> Result<MemberListFingerprint, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let f = s.client.group_member_list_fingerprint(conversation(&contact_id)?)?;
                Ok(MemberListFingerprint { words: f.words, epoch: f.epoch })
            })
        })
        .await
    }

    /// Marks a group member verified, or not, on this device.
    pub async fn set_group_member_verified(&self, contact_id: String, member_id: String, verified: bool) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move { Ok(s.client.set_group_member_verified(conversation(&contact_id)?, member(&member_id)?, verified)?) })
        })
        .await
    }

    /// Badges this account shows in the group.
    pub async fn shown_group_badges(&self, contact_id: String) -> Result<Vec<String>, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.shown_group_badges(conversation(&contact_id)?)?) })).await
    }

    /// Shows one of the account's badges to the group.
    pub async fn show_group_badge(&self, contact_id: String, badge: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.show_group_badge(conversation(&contact_id)?, &badge).await?) })).await
    }

    /// Stops showing a badge to the group.
    pub async fn hide_group_badge(&self, contact_id: String, badge: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.hide_group_badge(conversation(&contact_id)?, &badge).await?) })).await
    }
}
