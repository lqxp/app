//! A group's description and image. Only a role that manages the group's
//! policy may change them (the core checks, every member judges again);
//! the image is a WebP of at most 512 x 512 pixels in one object, as a
//! profile picture is.

use qxp_core::model::MediaId;

use crate::messages::conversation;
use crate::{QxpClient, QxpError};

/// What a group says about itself. `image` is a media cache entry (read it
/// like a contact's avatar with `open_media_piece`); it is absent while
/// `has_image` is true and the image is still fetched: a group change event
/// follows when it lands.
#[derive(uniffi::Record, Clone, Debug, PartialEq, Eq)]
pub struct GroupAbout {
    pub description: Option<String>,
    pub image: Option<String>,
    pub has_image: bool,
    pub may_edit: bool,
}

#[uniffi::export]
impl QxpClient {
    /// `NotFound` for a conversation that is not a held group.
    pub async fn group_about(&self, contact_id: String) -> Result<GroupAbout, QxpError> {
        self.call(move |s| {
            Box::pin(async move {
                let i = s.client.group_info(conversation(&contact_id)?)?;
                Ok(GroupAbout { description: i.description, image: i.image.as_ref().map(MediaId::to_text), has_image: i.has_image, may_edit: i.may_edit })
            })
        })
        .await
    }

    /// Empty clears it. `Core` past 512 bytes or for a role that may not
    /// change the group.
    pub async fn set_group_description(&self, contact_id: String, description: String) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_group_description(conversation(&contact_id)?, &description).await?) })).await
    }

    /// Sets the image, or removes it with `None`: a WebP of at most
    /// 512 x 512 pixels in one object, metadata removed by the core.
    /// `Invalid` for anything but a well-formed WebP, `Unsupported` for an
    /// image whose metadata cannot be removed, `Core` when too large or
    /// when our role may not change the group (checked before any upload).
    pub async fn set_group_image(&self, contact_id: String, image: Option<Vec<u8>>) -> Result<(), QxpError> {
        self.call(move |s| Box::pin(async move { Ok(s.client.set_group_image(conversation(&contact_id)?, image).await?) })).await
    }
}
