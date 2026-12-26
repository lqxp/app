package com.getqxchat.ui.core

/** One tab of a chat's shared media. */
enum class SharedKind { Media, Files, Links, Voice }

/** A kept message with a photo, video, file, voice memo or links; [links] only for [SharedKind.Links]. */
data class SharedItem(val message: Message, val links: List<String> = emptyList())

/** Newest first; [next] asks for the older page, null on the last one. */
data class SharedPage(val items: List<SharedItem>, val next: MessageId?)
