package com.getqxchat.ui.screens

import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.ui.window.SecureFlagPolicy

@OptIn(ExperimentalMaterial3Api::class)
internal actual fun secretSheetProperties() = ModalBottomSheetProperties(securePolicy = SecureFlagPolicy.SecureOn)
