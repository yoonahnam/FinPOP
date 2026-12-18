package com.finpop.app.feature.game

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.ui.FinPopColors as C
import com.finpop.app.ui.component.TicketDialog

@Composable
internal fun GameMenuPopup(
    onClose: () -> Unit,
    onPause: (() -> Unit)?,
    onAbandon: (() -> Unit)?,
    onLogout: (() -> Unit)?,
    showLogout: Boolean,
) {
    TicketDialog("메뉴", onClose, headerAction = {
        IconButton(onClick = { onPause?.invoke() }, enabled = onPause != null,
            modifier = Modifier.semantics { contentDescription = "대결 일시정지" }) {
            Row(Modifier.size(32.dp).background(C.Cream, RoundedCornerShape(5.dp)),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically) {
                repeat(2) {
                    Box(Modifier.size(4.dp, 15.dp).background(if (onPause != null) C.Ink else C.Line))
                }
            }
        }
    }) {
        SoundAndRules()
        Text("시간을 멈추려면 상단의 Ⅱ를 눌러 주세요.", color = C.Muted, fontSize = 13.sp)
        MatchMenuActions(showLogout, onLogout, onAbandon)
    }
}

@Composable
internal fun MatchMenuActions(
    showLogout: Boolean,
    onLogout: (() -> Unit)?,
    onAbandon: (() -> Unit)?,
    onLobby: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    HorizontalDivider(color = C.Line)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        @Composable
        fun Action(label: String, action: (() -> Unit)?, tint: Color = C.Muted) {
            TextButton(
                onClick = { action?.invoke() },
                enabled = enabled && action != null,
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 2.dp),
                colors = ButtonDefaults.textButtonColors(contentColor = tint),
            ) {
                Text(label, fontWeight = FontWeight.Bold)
            }
        }
        if (onLobby != null) {
            Action("대기방", onLobby, C.Blue)
            VerticalDivider(Modifier.height(18.dp), color = C.Line)
        }
        if (showLogout) {
            Action("로그아웃", onLogout)
            VerticalDivider(Modifier.height(18.dp), color = C.Line)
        }
        Action("대결 포기", onAbandon, Color(0xFFB91C1C))
    }
}
