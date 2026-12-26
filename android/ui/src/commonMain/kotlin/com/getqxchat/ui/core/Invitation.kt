package com.getqxchat.ui.core

import kotlin.io.encoding.Base64

/** 32 bytes in base64url without padding: the last character carries four bits, so only these can end it. */
private const val TOKEN = "[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]"
private val InLink = Regex("/app/signup#($TOKEN)(?![A-Za-z0-9_-])")
private val Alone = Regex(TOKEN)

/**
 * The personal invitation in [text]: a whole link, with a message around it or not, or its last part alone.
 * Null when there is none or it is damaged. The link's host is not checked: only this app's own server is
 * ever told of the invitation. The caller closes the result.
 */
fun invitationIn(text: CharSequence): Secret? {
    val token = InLink.find(text)?.groupValues?.get(1) ?: text.trim().toString().takeIf(Alone::matches) ?: return null
    return Secret.adopt(Base64.UrlSafe.withPadding(Base64.PaddingOption.ABSENT).decode(token))
}
