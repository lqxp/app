//! Groups: create, invite (contacts or a link), join, members and roles,
//! moderation, policy, the admin log and polls, with the names of the web
//! client's core API. A group is a conversation: texts, replies, mentions
//! and the message list go through `send` and `message_page` like any
//! other. Members are named by their `member` id (a contact key of that
//! group only).

use qxp_core::model::{
    AdminAction as CoreAdminAction, Day, ExpiryTimer, GroupKind, GroupPolicyChange, GroupRole, InviteId, JoinRule, MemberRef,
    PollCreate,
};

use crate::messages::{conversation, member, message_id};
use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum GroupKind {
    Classic,
    Community,
    /// A room of a Kêr: its members' rights come from the Kêr state log.
    KerRoom,
}

#[uniffi::remote(Enum)]
pub enum GroupRole {
    Owner,
    Admin,
    Moderator,
}

#[uniffi::remote(Enum)]
pub enum JoinRule {
    InviteOnly,
    Approval,
    Open,
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct GroupInfo {
    pub contact_id: String,
    pub name: String,
    pub kind: GroupKind,
    pub timer: ExpiryTimer,
    pub members: u32,
    pub own_role: Option<GroupRole>,
    /// We were removed: the history stays, nothing more is sent.
    pub removed: bool,
    pub locked: bool,
    pub slow_mode_s: u16,
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct GroupMember {
    pub member: String,
    /// The name the member chose for this group, once known.
    pub display_name: Option<String>,
    pub role: Option<GroupRole>,
    pub devices: u16,
    /// MLS leaves of the member's devices in the current epoch: a call
    /// peer's verified leaf maps to its member here.
    pub leaves: Vec<u32>,
    pub me: bool,
    pub muted_until_ms: Option<u64>,
    /// This device verified the member.
    pub verified: bool,
    /// Badges the member shows in this group, verified.
    pub badges: Vec<String>,
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct GroupPolicy {
    pub kind: GroupKind,
    pub join: JoinRule,
    pub locked: bool,
    pub slow_mode_seconds: u16,
    pub member_cap: u16,
    pub timer: ExpiryTimer,
    pub bans: u32,
    /// Off: no member rings the group or joins its voice room.
    pub calls_enabled: bool,
    /// Only the owner and the admins start a call or open the voice room.
    pub calls_admins_only: bool,
}

/// Fields left `None` keep their value.
#[derive(uniffi::Record, Debug, Default)]
pub struct GroupPolicyEdit {
    pub join: Option<JoinRule>,
    pub locked: Option<bool>,
    pub slow_mode_seconds: Option<u16>,
    pub member_cap: Option<u16>,
    pub calls_enabled: Option<bool>,
    pub calls_admins_only: Option<bool>,
}

/// One of our open invite links: `uses` 0 is unlimited; valid through
/// `expires_day` (days since 1970-01-01 UTC).
#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct InviteLink {
    pub invite: String,
    pub uses: u16,
    pub used: u16,
    pub approval: bool,
    pub expires_day: u32,
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct JoinRequest {
    pub request: String,
    pub display_name: String,
    pub invite: String,
}

#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum AdminAction {
    Added { member: String },
    Removed { member: String },
    Banned { member: String },
    Unbanned { member: String },
    RoleChanged { member: String, role: Option<GroupRole> },
    SettingsChanged,
    Muted { member: String, until_ms: u64 },
    Unmuted { member: String },
    MessagesDeleted { count: u16 },
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct AdminLogEntry {
    pub at_ms: u64,
    pub actor: String,
    pub action: AdminAction,
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct PollOption {
    pub text: String,
    /// Members who chose it: votes are not anonymous.
    pub voters: Vec<String>,
}

#[derive(uniffi::Record, Debug, PartialEq, Eq)]
pub struct Poll {
    pub poll: String,
    pub question: String,
    pub options: Vec<PollOption>,
    pub multi: bool,
    /// Days since 1970-01-01 UTC.
    pub closes_at_day: Option<u32>,
    pub closed: bool,
    pub voters: u32,
    /// Bit set of our choices.
    pub own_choices: u16,
    pub can_close: bool,
}

fn text(m: MemberRef) -> String {
    m.0.to_text()
}

fn action(a: CoreAdminAction) -> AdminAction {
    match a {
        CoreAdminAction::Added { member } => AdminAction::Added { member: text(member) },
        CoreAdminAction::Removed { member } => AdminAction::Removed { member: text(member) },
        CoreAdminAction::Banned { member } => AdminAction::Banned { member: text(member) },
        CoreAdminAction::Unbanned { member } => AdminAction::Unbanned { member: text(member) },
        CoreAdminAction::RoleChanged { member, role } => AdminAction::RoleChanged { member: text(member), role },
        CoreAdminAction::SettingsChanged => AdminAction::SettingsChanged,
        CoreAdminAction::Muted { member, until_ms } => AdminAction::Muted { member: text(member), until_ms },
        CoreAdminAction::Unmuted { member } => AdminAction::Unmuted { member: text(member) },
        CoreAdminAction::MessagesDeleted { count } => AdminAction::MessagesDeleted { count },
    }
}

fn members(ids: &[String]) -> Result<Vec<MemberRef>, QxpError> {
    ids.iter().map(|m| member(m)).collect()
}

#[uniffi::export]
impl QxpClient {
    /// A group with this device as its only member and owner; returns its
    /// conversation id.
    pub async fn create_group(&self, name: String, kind: GroupKind) -> Result<String, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.create_group(&name, kind)?.to_text()) })).await
    }

    pub async fn groups(&self) -> Result<Vec<GroupInfo>, QxpError> {
        self.call(|s| {
            Box::pin(async move {
                Ok(s.client
                    .groups()
                    .into_iter()
                    .map(|g| GroupInfo {
                        contact_id: g.conversation.to_text(),
                        name: g.name,
                        kind: g.kind,
                        timer: g.timer,
                        members: g.members,
                        own_role: g.own_role,
                        removed: g.removed,
                        locked: g.locked,
                        slow_mode_s: g.slow_mode_s,
                    })
                    .collect())
            })
        })
        .await
    }

    pub async fn group_members(&self, contact_id: String) -> Result<Vec<GroupMember>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let id = conversation(&contact_id)?;
                let mut badges = s.client.group_member_badges(id)?;
                Ok(s.client
                    .group_members(id)?
                    .into_iter()
                    .map(|m| GroupMember {
                        member: text(m.member),
                        display_name: m.display_name,
                        role: m.role,
                        devices: m.devices,
                        leaves: m.leaves,
                        me: m.me,
                        muted_until_ms: m.muted_until_ms,
                        verified: m.verified,
                        badges: badges.iter().position(|(b, _)| *b == m.member).map(|i| badges.swap_remove(i).1).unwrap_or_default(),
                    })
                    .collect())
            })
        })
        .await
    }

    /// Each contact gets the invitation in its one-to-one conversation.
    pub async fn invite_contacts_to_group(&self, contact_id: String, contacts: Vec<String>) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.invite_contacts_to_group(conversation(&contact_id)?, &contacts).await?) }))
            .await
    }

    /// An invite link: `uses` 0 for unlimited, `approval` to decide each
    /// request, valid `days` (1 to 7).
    pub async fn create_group_invite(&self, contact_id: String, uses: u16, approval: bool, days: u32) -> Result<String, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.create_group_invite(conversation(&contact_id)?, uses, approval, days).await?) }))
            .await
    }

    pub async fn revoke_group_invite(&self, contact_id: String, invite: String) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let invite = InviteId::from_text(&invite)?;
                Ok(s.client.revoke_group_invite(conversation(&contact_id)?, invite).await?)
            })
        })
        .await
    }

    /// Asks to join the group of a link under `display_name`; returns the
    /// group's title. The group appears once an admin accepts.
    pub async fn join_group_by_link(&self, link: String, display_name: String) -> Result<String, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.join_group_by_link(&link, &display_name).await?) })).await
    }

    /// Our open invite links (not revoked, expired or used up), oldest
    /// first; `revoke_group_invite` takes `InviteLink::invite`.
    pub async fn group_invite_links(&self, contact_id: String) -> Result<Vec<InviteLink>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                Ok(s.client
                    .group_invite_links(conversation(&contact_id)?)?
                    .into_iter()
                    .map(|l| InviteLink { invite: l.invite.to_text(), uses: l.uses, used: l.used, approval: l.approval, expires_day: l.expires_day.0 })
                    .collect())
            })
        })
        .await
    }

    pub async fn group_join_requests(&self, contact_id: String) -> Result<Vec<JoinRequest>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                Ok(s.client
                    .group_join_requests(conversation(&contact_id)?)?
                    .into_iter()
                    .map(|r| JoinRequest { request: r.request, display_name: r.display_name, invite: r.invite.to_text() })
                    .collect())
            })
        })
        .await
    }

    pub async fn decide_join_request(&self, contact_id: String, request: String, accept: bool) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.decide_join_request(conversation(&contact_id)?, &request, accept).await?) }))
            .await
    }

    pub async fn leave_group(&self, contact_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.leave_group(conversation(&contact_id)?).await?) })).await
    }

    pub async fn remove_group_member(&self, contact_id: String, member_id: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.remove_group_member(conversation(&contact_id)?, member(&member_id)?).await?) }))
            .await
    }

    /// Gives a member a role, or takes it back with `None`.
    pub async fn set_group_role(&self, contact_id: String, member_id: String, role: Option<GroupRole>) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move { Ok(s.client.set_group_role(conversation(&contact_id)?, member(&member_id)?, role).await?) })
        })
        .await
    }

    pub async fn ban_group_members(&self, contact_id: String, members_ids: Vec<String>) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.ban_group_members(conversation(&contact_id)?, &members(&members_ids)?).await?) }))
            .await
    }

    pub async fn unban_group_members(&self, contact_id: String, members_ids: Vec<String>) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move { Ok(s.client.unban_group_members(conversation(&contact_id)?, &members(&members_ids)?).await?) })
        })
        .await
    }

    pub async fn group_bans(&self, contact_id: String) -> Result<Vec<String>, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.group_bans(conversation(&contact_id)?)?.into_iter().map(text).collect()) }))
            .await
    }

    /// Mutes a member until `until_ms`, or unmutes with `None`.
    pub async fn mute_group_member(&self, contact_id: String, member_id: String, until_ms: Option<u64>) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move { Ok(s.client.mute_group_member(conversation(&contact_id)?, member(&member_id)?, until_ms).await?) })
        })
        .await
    }

    /// Deletes messages of others for everyone, as a moderator.
    pub async fn moderator_delete(&self, contact_id: String, targets: Vec<String>) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let targets = targets.iter().map(|t| message_id(t)).collect::<Result<_, _>>()?;
                Ok(s.client.moderator_delete(conversation(&contact_id)?, targets).await?)
            })
        })
        .await
    }

    /// The admin log, oldest first.
    pub async fn group_admin_log(&self, contact_id: String) -> Result<Vec<AdminLogEntry>, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                Ok(s.client
                    .group_admin_log(conversation(&contact_id)?)?
                    .into_iter()
                    .map(|e| AdminLogEntry { at_ms: e.at_ms, actor: text(e.actor), action: action(e.action) })
                    .collect())
            })
        })
        .await
    }

    pub async fn group_policy(&self, contact_id: String) -> Result<GroupPolicy, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let p = s.client.group_policy(conversation(&contact_id)?)?;
                Ok(GroupPolicy {
                    kind: p.kind,
                    join: p.join,
                    locked: p.locked,
                    slow_mode_seconds: p.slow_mode_seconds,
                    member_cap: p.member_cap,
                    timer: p.timer,
                    bans: p.bans,
                    calls_enabled: p.calls_enabled,
                    calls_admins_only: p.calls_admins_only,
                })
            })
        })
        .await
    }

    /// One commit with the fields given, effective once the feed orders it.
    pub async fn set_group_policy(&self, contact_id: String, edit: GroupPolicyEdit) -> Result<(), QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let change = GroupPolicyChange {
                    join: edit.join,
                    locked: edit.locked,
                    slow_mode_seconds: edit.slow_mode_seconds,
                    member_cap: edit.member_cap,
                    calls_enabled: edit.calls_enabled,
                    calls_admins_only: edit.calls_admins_only,
                };
                Ok(s.client.set_group_policy(conversation(&contact_id)?, change).await?)
            })
        })
        .await
    }

    pub async fn set_group_timer(&self, contact_id: String, timer: ExpiryTimer) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_group_timer(conversation(&contact_id)?, timer).await?) })).await
    }

    /// Posts a poll (2 to 10 options); returns its message id.
    pub async fn create_poll(
        &self,
        contact_id: String,
        question: String,
        options: Vec<String>,
        multi: bool,
        closes_at_day: Option<u32>,
    ) -> Result<String, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let poll = PollCreate { question, options, multi, closes_at_day: closes_at_day.map(Day) };
                Ok(s.client.create_poll(conversation(&contact_id)?, poll).await?.to_text())
            })
        })
        .await
    }

    /// Replaces our vote with `choices`, a bit set of option indices.
    pub async fn vote_poll(&self, contact_id: String, poll: String, choices: u16) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.vote_poll(conversation(&contact_id)?, message_id(&poll)?, choices).await?) }))
            .await
    }

    pub async fn close_poll(&self, contact_id: String, poll: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.close_poll(conversation(&contact_id)?, message_id(&poll)?).await?) })).await
    }

    pub async fn poll(&self, contact_id: String, poll: String) -> Result<Poll, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let p = s.client.poll_view(conversation(&contact_id)?, message_id(&poll)?)?;
                Ok(Poll {
                    poll: p.poll.to_text(),
                    question: p.question,
                    options: p
                        .options
                        .into_iter()
                        .map(|o| PollOption { text: o.text, voters: o.voters.into_iter().map(text).collect() })
                        .collect(),
                    multi: p.multi,
                    closes_at_day: p.closes_at_day.map(|d| d.0),
                    closed: p.closed,
                    voters: p.voters,
                    own_choices: p.own_choices,
                    can_close: p.can_close,
                })
            })
        })
        .await
    }
}
