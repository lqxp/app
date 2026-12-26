package com.getqxchat.ui

import org.junit.Test

/**
 * Every screenshot state of the screens again at the
 * system font scale 2.0 (Android's largest), with the same checks
 * ([assertAccessible]): no text cut off, every control named and 48 dp.
 */
class A11yScaleTest {
    private fun scaled(vararg runs: () -> Unit) {
        A11y.fontScale = 2f
        try {
            for (run in runs) run()
        } finally {
            A11y.fontScale = 1f
        }
    }

    @Test fun chatList() = scaled({ ChatListFlagsTest().everyStateAsTheAppShowsIt() })

    @Test fun sharedMedia() = scaled({ SharedMediaTest().screenshotsOfEveryState() })

    @Test fun emojiPicker() = EmojiPickerTest().let { scaled(it::pickerFirstOpen, it::pickerWithRecentsAndATone, it::pickerSearchInFrench, it::pickerNoResult, it::shortcodeSuggestionsInTheComposer) }

    // The pages of calls at twice the size are PlacesShotsTest's, which has its own scale.
    @Test fun callHistory() = CallHistoryTest().let { scaled(it::theClearQuestionReads, it::theClearQuestionReadsInTheDark, { PlacesShotsTest().callsOnAPhone() }, { PlacesShotsTest().callsOnAComputer() }) }

    @Test fun devicesPairingBackups() = DevicesScreensTest().let { scaled(it::shotsDevices, it::shotsPairing, it::shotsBackups) }

    @Test fun opsecAndNotificationDetail() = OpsecShotsTest().let { scaled(it::notifyHidden, it::notifyFull, it::notifyMaximum, it::lockAndScreenAndroid, it::lockAndScreenDesktop) }

    @Test fun unlockMethods() = UnlockScreensTest().let { scaled(it::shotsLockScreen, it::shotsFirstRun, it::shotsSettings, it::shotsSheets) }

    @Test fun profileEditor() = OwnProfileShotsTest().let { scaled(it::populated, it::empty, it::overflow, it::loadError, it::badLink, it::bannerRefused, it::saved) }

    @Test fun messageScreens() = ShotsMatrixTest().let {
        scaled(it::forwardSheet, it::forwardedMark, it::pinnedBar, it::pinAction, it::ticks, it::notSent, it::messageInfo, it::deleteForMe, it::voiceNotes, it::markdown, it::messageSearch)
    }
}
