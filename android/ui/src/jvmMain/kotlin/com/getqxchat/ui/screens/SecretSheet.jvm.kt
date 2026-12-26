package com.getqxchat.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheetProperties

// Desktop windows have no screenshot protection to ask for.
@OptIn(ExperimentalMaterial3Api::class)
internal actual fun secretSheetProperties() = ModalBottomSheetProperties()
