//! The default public channel. Every account reads it: `open_channel` when
//! it comes on screen, `sync_channel` in a loop while it stays there,
//! `close_channel` when it leaves (nothing is pushed for a closed channel).
//! `NotFound` when the configuration has no channel.

use qxp_core::client::feedconn::FeedStatus;
use qxp_core::model::{ChannelHealth, ChannelRemoval, ChannelStatusView};

use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum ChannelHealth {
    Ok,
    /// Shown differently to different readers: nothing is read until the
    /// user acknowledges it.
    SplitView,
    /// Posts under a signed head were missing twice: later posts wait.
    Withheld,
    /// The newest head lacks enough witness cosignatures yet.
    AwaitingWitnesses,
    /// The cosignatures did not come in time: newer posts wait.
    NotWitnessed,
    /// No cosigned head for over an hour: shown posts may be out of date.
    Stale,
}

#[uniffi::remote(Enum)]
pub enum ChannelRemoval {
    Moderator,
    Owner,
}

#[uniffi::remote(Record)]
pub struct ChannelStatusView {
    pub channel: String,
    pub name: Option<String>,
    pub description: Option<String>,
    pub open: bool,
    pub health: ChannelHealth,
    pub tree_size: u64,
    pub head_time_ms: Option<u64>,
    pub posts: u32,
}

/// One post, covered by a witnessed head of the channel log.
#[derive(uniffi::Record, Debug)]
pub struct ChannelPostView {
    /// Leaf index in the channel log (unique, increasing).
    pub index: u64,
    /// Display name of the moderator's certificate.
    pub author: String,
    /// Base64url SHA-256 of the moderator's key.
    pub moderator: String,
    /// Days since 1970-01-01 UTC.
    pub day: u32,
    pub reply_to: Option<u64>,
    /// Empty when the post was removed.
    pub text: String,
    pub removed: Option<ChannelRemoval>,
}

#[derive(uniffi::Record, Debug)]
pub struct ChannelPage {
    pub posts: Vec<ChannelPostView>,
    /// `before` of the next older page; absent at the start.
    pub before: Option<u64>,
}

#[derive(uniffi::Enum, Debug, PartialEq, Eq)]
pub enum ChannelSync {
    Continue,
    /// The connection was closed: call `open_channel` again (it also
    /// fetches the posts that were missing).
    Reconnect,
}

#[uniffi::export]
impl QxpClient {
    pub async fn channel_status(&self) -> Result<ChannelStatusView, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.channel_status()?) })).await
    }

    /// Up to `limit` (at most 200) verified posts older than `before`
    /// (the newest when absent), oldest first.
    pub async fn channel_posts(&self, before: Option<u64>, limit: u32) -> Result<ChannelPage, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let page = s.client.channel_posts(before, limit)?;
                Ok(ChannelPage {
                    posts: page
                        .posts
                        .into_iter()
                        .map(|p| ChannelPostView {
                            index: p.index,
                            author: p.author,
                            moderator: p.moderator,
                            day: p.day.0,
                            reply_to: p.reply_to,
                            text: p.text,
                            removed: p.removed,
                        })
                        .collect(),
                    before: page.before,
                })
            })
        })
        .await
    }

    /// Opens the reader connection (one subscription token): what was
    /// posted since the last verified head comes first, then new posts
    /// live. `State` while a split view is not acknowledged.
    pub async fn open_channel(&self) -> Result<(), QxpError> {
        self.call(|s| {
            Box::pin(async move {
                if let Some(old) = s.channel.take() {
                    s.client.close_channel(old).await;
                }
                s.channel = Some(s.client.open_channel().await?);
                Ok(())
            })
        })
        .await
    }

    /// Processes the reader connection until it is silent for `idle_ms`.
    pub async fn sync_channel(&self, idle_ms: u64) -> Result<ChannelSync, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let Some(mut conn) = s.channel.take() else {
                    return Ok(ChannelSync::Reconnect);
                };
                match s.client.sync_channel(&mut conn, idle_ms).await {
                    Ok(FeedStatus::Continue) => {
                        s.channel = Some(conn);
                        Ok(ChannelSync::Continue)
                    }
                    Ok(FeedStatus::Reconnect) => {
                        s.client.close_channel(conn).await;
                        Ok(ChannelSync::Reconnect)
                    }
                    Err(e) => {
                        s.client.close_channel(conn).await;
                        Err(e.into())
                    }
                }
            })
        })
        .await
    }

    pub async fn close_channel(&self) -> Result<(), QxpError> {
        self.call(|s| {
            Box::pin(async move {
                if let Some(conn) = s.channel.take() {
                    s.client.close_channel(conn).await;
                }
                Ok(())
            })
        })
        .await
    }

    /// The user saw the split view alarm: the channel is read again from
    /// its first post on the next `open_channel`.
    pub async fn acknowledge_channel_split_view(&self) -> Result<(), QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.acknowledge_channel_split_view()?) })).await
    }
}
