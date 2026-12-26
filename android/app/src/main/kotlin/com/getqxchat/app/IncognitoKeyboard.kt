package com.getqxchat.app

import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.runtime.Composable
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.InterceptPlatformTextInput
import androidx.compose.ui.platform.PlatformTextInputMethodRequest

/**
 * Every text field below asks the keyboard not to learn what
 * is typed (IME_FLAG_NO_PERSONALIZED_LEARNING). It is a request: a
 * keyboard may ignore it, and the row says so.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun IncognitoKeyboard(on: Boolean, content: @Composable () -> Unit) {
    if (!on) return content()
    InterceptPlatformTextInput(
        interceptor = { request, next ->
            val incognito = object : PlatformTextInputMethodRequest {
                override fun createInputConnection(outAttributes: EditorInfo): InputConnection {
                    val connection = request.createInputConnection(outAttributes)
                    outAttributes.imeOptions = outAttributes.imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                    return connection
                }
            }
            next.startInputMethod(incognito)
        },
        content = content,
    )
}
