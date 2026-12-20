package com.finpop.app.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
internal fun ErrorNoticePopup(
    title: String,
    message: String,
    retryLabel: String,
    onRetry: () -> Unit,
    secondaryLabel: String,
    onSecondary: () -> Unit,
    retryEnabled: Boolean = true,
    onClose: (() -> Unit)? = null,
) {
    TicketDialog("오류 안내", onClose, headerColor = Color(0xFFDC3238)) {
        TicketMessage("$title\n\n$message")
        TicketAction(retryLabel, onRetry, primary = true, enabled = retryEnabled)
        TicketAction(secondaryLabel, onSecondary)
    }
}
