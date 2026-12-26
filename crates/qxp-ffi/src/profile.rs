//! Our profile and what each contact shared: bio, pronouns, accent colour,
//! manual status, the blocks of the page, banner, voice hello. Every bound
//! (links: at most 4, `https` only, 128 bytes, no user info; texts; a
//! banner that is a WebP of at most 1 024 x 512 pixels in one object; 15 s
//! of voice) is enforced by the core, never by the caller. Sharing per contact is `ConversationSettings.profile`.

use qxp_core::model::{
    ContactProfile, MediaId, NamedLink, Profile, ProfileBlock as CoreBlock, ProfileLink, SeedColor, Status, StatusKind, TimeZone, VoiceHello,
};

use crate::messages::conversation;
use crate::{QxpClient, QxpError};

#[uniffi::remote(Enum)]
pub enum StatusKind {
    Online,
    Idle,
    DoNotDisturb,
    Invisible,
    Busy,
    Away,
}

/// One badge, as arranged or as it is to be drawn. Colour: 0 its own, 1 to
/// 10 the palette, 11 the accent of the profile.
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct BadgeStyle {
    pub badge: String,
    pub colour: u8,
    pub beside: bool,
}

/// Badges in the order to draw them, and the colour of those not listed.
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct BadgeLook {
    pub colour: u8,
    pub badges: Vec<BadgeStyle>,
}

impl From<qxp_core::model::BadgeStyle> for BadgeStyle {
    fn from(b: qxp_core::model::BadgeStyle) -> Self {
        Self { badge: b.badge, colour: b.colour, beside: b.beside }
    }
}

impl From<qxp_core::model::BadgeLook> for BadgeLook {
    fn from(l: qxp_core::model::BadgeLook) -> Self {
        Self { colour: l.colour, badges: l.badges.into_iter().map(Into::into).collect() }
    }
}

impl From<BadgeLook> for qxp_core::model::BadgeLook {
    fn from(l: BadgeLook) -> Self {
        let style = |b: BadgeStyle| qxp_core::model::BadgeStyle { badge: b.badge, colour: b.colour, beside: b.beside };
        Self { colour: l.colour, badges: l.badges.into_iter().map(style).collect() }
    }
}

/// A manual status. On a contact's profile, `expires_at_ms` is on this
/// device's clock.
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ProfileStatus {
    pub kind: StatusKind,
    pub text: Option<String>,
    pub expires_at_ms: Option<u64>,
}

/// A link of a profile. `url` is the real address: show its host beside
/// `name`, which proves nothing and is absent on a contact's link when it
/// read like another address.
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct ProfileLinkEntry {
    pub url: String,
    pub name: Option<String>,
}

/// A recorded hello as drawn before it is played: 48 heights, 0 to 255.
/// `media` is its media cache entry once fetched (`fetch_voice_hello`).
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct VoiceHelloInfo {
    pub duration_ms: u32,
    pub waveform: Vec<u8>,
    pub media: Option<String>,
}

/// A block of a profile page, in the order chosen. `Friends` and `Kers`
/// only hold a place: the core cannot tell what is in common. `Unknown`
/// comes from a later version: never drawn, given back untouched.
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Enum)]
pub enum ProfileBlock {
    Links { links: Vec<ProfileLinkEntry> },
    /// `hello` is filled when read and ignored when set.
    Voice { hello: Option<VoiceHelloInfo> },
    /// A name of the tz database.
    TimeZone { zone: String },
    Friends,
    Kers,
    Badges,
    Unknown { code: u32, data: Vec<u8> },
}

fn block_out(b: CoreBlock) -> ProfileBlock {
    match b {
        CoreBlock::Links { links } => {
            ProfileBlock::Links { links: links.into_iter().map(|l| ProfileLinkEntry { url: l.url.into(), name: l.name }).collect() }
        }
        CoreBlock::Voice { hello } => ProfileBlock::Voice {
            hello: hello.map(|VoiceHello { duration_ms, waveform, media }| VoiceHelloInfo { duration_ms, waveform, media: media.as_ref().map(MediaId::to_text) }),
        },
        CoreBlock::TimeZone { zone } => ProfileBlock::TimeZone { zone: zone.into() },
        CoreBlock::Friends => ProfileBlock::Friends,
        CoreBlock::Kers => ProfileBlock::Kers,
        CoreBlock::Badges => ProfileBlock::Badges,
        CoreBlock::Unknown { code, data } => ProfileBlock::Unknown { code, data },
    }
}

fn block_in(b: ProfileBlock) -> Result<CoreBlock, QxpError> {
    Ok(match b {
        ProfileBlock::Links { links } => {
            let link = |l: ProfileLinkEntry| Ok(NamedLink { url: ProfileLink::parse(&l.url).ok_or(QxpError::Invalid)?, name: l.name });
            CoreBlock::Links { links: links.into_iter().map(link).collect::<Result<_, QxpError>>()? }
        }
        ProfileBlock::Voice { .. } => CoreBlock::Voice { hello: None },
        ProfileBlock::TimeZone { zone } => CoreBlock::TimeZone { zone: TimeZone::parse(&zone).ok_or(QxpError::Invalid)? },
        ProfileBlock::Friends => CoreBlock::Friends,
        ProfileBlock::Kers => CoreBlock::Kers,
        ProfileBlock::Badges => CoreBlock::Badges,
        ProfileBlock::Unknown { code, data } => CoreBlock::Unknown { code, data },
    })
}

/// Our profile as edited. `accent` is `0xRRGGBB`.
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct OwnProfile {
    pub display_name: String,
    pub bio: Option<String>,
    pub pronouns: Option<String>,
    pub accent: Option<u32>,
    pub status: Option<ProfileStatus>,
    pub blocks: Vec<ProfileBlock>,
    /// How the blocks are arranged, 0 the pile. `None`: the pile when read,
    /// no change when set. Give an unknown number back as it is.
    pub layout: Option<u32>,
    /// The shape of the picture: 0 the cookie with 9 sides, 1 round, 2 to 5
    /// the cookies with 4, 6, 7 and 12 sides. `None` like `layout`.
    pub picture_shape: Option<u32>,
}

/// What a contact shared. `avatar` and `banner` are media cache entries
/// (read them like an attachment's file with `open_media_piece`); they are
/// absent when none was shared or it is not fetched yet.
#[derive(Clone, Debug, PartialEq, Eq, uniffi::Record)]
pub struct SharedProfile {
    pub display_name: String,
    pub bio: Option<String>,
    pub pronouns: Option<String>,
    pub accent: Option<u32>,
    pub status: Option<ProfileStatus>,
    pub avatar: Option<String>,
    pub banner: Option<String>,
    /// Without those a later version added.
    pub blocks: Vec<ProfileBlock>,
    /// `None` for the pile, and for an arrangement this version does not
    /// know.
    pub layout: Option<u32>,
    /// `None` for the default shape, and for one this version does not know.
    pub picture_shape: Option<u32>,
}

fn status_out(s: Status) -> ProfileStatus {
    ProfileStatus { kind: s.kind, text: s.text, expires_at_ms: s.expires_at_ms }
}

impl From<Profile> for OwnProfile {
    fn from(p: Profile) -> Self {
        Self {
            display_name: p.display_name,
            bio: p.bio,
            pronouns: p.pronouns,
            accent: p.accent.map(SeedColor::rgb),
            status: p.status.map(status_out),
            blocks: p.blocks.into_iter().map(block_out).collect(),
            layout: p.layout,
            picture_shape: p.picture_shape,
        }
    }
}

impl From<ContactProfile> for SharedProfile {
    fn from(p: ContactProfile) -> Self {
        Self {
            display_name: p.display_name,
            bio: p.bio,
            pronouns: p.pronouns,
            accent: p.accent.map(SeedColor::rgb),
            status: p.status.map(status_out),
            avatar: p.avatar.as_ref().map(MediaId::to_text),
            banner: p.banner.as_ref().map(MediaId::to_text),
            blocks: p.blocks.into_iter().map(block_out).collect(),
            layout: p.layout,
            picture_shape: p.picture_shape,
        }
    }
}

/// `Invalid` for a colour above `0xffffff`, a link that is not a plain
/// `https` link of at most 128 bytes or a bad time zone name (the types'
/// own parsers decide).
fn profile_in(p: OwnProfile) -> Result<Profile, QxpError> {
    Ok(Profile {
        display_name: p.display_name,
        bio: p.bio,
        pronouns: p.pronouns,
        accent: p.accent.map(|c| SeedColor::new(c).ok_or(QxpError::Invalid)).transpose()?,
        status: p.status.map(|s| Status { kind: s.kind, text: s.text, expires_at_ms: s.expires_at_ms }),
        blocks: p.blocks.into_iter().map(block_in).collect::<Result<_, _>>()?,
        layout: p.layout,
        picture_shape: p.picture_shape,
    })
}

#[uniffi::export]
impl QxpClient {
    /// Our profile; an expired status is absent.
    pub async fn own_profile(&self) -> Result<OwnProfile, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.profile().into()) })).await
    }

    /// Stores our profile; each contact receives it at its own random time
    /// within the profile delay. `Invalid` for an empty name, a bad link or
    /// colour, a link name that reads like another address, a kind of block
    /// listed twice, a status expiry not within the next 30 days; a field
    /// over its bound (name 64 characters, bio 190 bytes, pronouns 32,
    /// status text 64, more than 4 links, 80 bytes of link name) is refused
    /// as well (`Core`). Without a `Voice` block the voice hello is erased.
    pub async fn set_profile(&self, profile: OwnProfile) -> Result<(), QxpError> {
        let profile = profile_in(profile)?;
        self.call(move |s| Box::pin(async move { Ok(s.client.set_profile(profile)?) })).await
    }

    /// Sets the avatar, or removes it with `None`: a WebP of at most
    /// 512 × 512 pixels in one object, metadata removed by the core.
    pub async fn set_avatar(&self, image: Option<Vec<u8>>) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_avatar(image)?) })).await
    }

    /// The avatar as sent (WebP without metadata), if any.
    pub async fn avatar(&self) -> Result<Option<Vec<u8>>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.avatar()) })).await
    }

    /// Sets our banner, or removes it with `None`: a WebP of at most
    /// 1 024 x 512 pixels in one object. `Invalid` for anything but a
    /// well-formed WebP, `Unsupported` for an image whose metadata cannot
    /// be removed, `Core` past 1 024 x 512 pixels or one object.
    pub async fn set_banner(&self, image: Option<Vec<u8>>) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_banner(image)?) })).await
    }

    /// Our banner as sent (WebP without metadata), if any.
    pub async fn banner(&self) -> Result<Option<Vec<u8>>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.banner()) })).await
    }

    /// Order, places and colours of our badges.
    pub async fn badge_look(&self) -> Result<BadgeLook, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.badge_look().into()) })).await
    }

    /// Arranges and colours our badges: at most 8, 3 beside the name,
    /// colours 0 to 11. `Invalid` or `Core` for anything else.
    pub async fn set_badge_look(&self, look: BadgeLook) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_badge_look(&look.into())?) })).await
    }

    /// The contact's proven badges, as they are to be drawn.
    pub async fn contact_badge_styles(&self, contact_id: String) -> Result<Vec<BadgeStyle>, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.contact_badge_styles(&contact_id).into_iter().map(Into::into).collect()) })).await
    }

    /// Sets our voice hello, or removes it and its block with `None`: a
    /// packed memo of at most 15 s and exactly 48 wave heights. A page
    /// without a `Voice` block gets one, last. `Invalid` for anything else,
    /// `Core` past 15 s.
    pub async fn set_voice_hello(&self, memo: Option<Vec<u8>>, waveform: Vec<u8>) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_voice_hello(memo.map(|m| (m, waveform)))?) })).await
    }

    /// Our voice hello as recorded, if any.
    pub async fn voice_hello(&self) -> Result<Option<Vec<u8>>, QxpError> {
        self.call(|s| Box::pin(async move { Ok(s.client.voice_hello()) })).await
    }

    /// Fetches a contact's voice hello when the user plays it: its media
    /// cache entry. `NotFound` for an unknown conversation or a contact
    /// without one, `Invalid` when it is not the recording announced.
    pub async fn fetch_voice_hello(&self, contact_id: String) -> Result<String, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.fetch_voice_hello(conversation(&contact_id)?).await?.to_text()) })).await
    }

    /// What the contact of a conversation shared; an expired status is
    /// absent. `NotFound` for an unknown conversation.
    pub async fn contact_profile(&self, contact_id: String) -> Result<SharedProfile, QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.contact_profile(conversation(&contact_id)?)?.into()) })).await
    }
}
