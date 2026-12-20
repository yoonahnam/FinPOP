package com.finpop.app.ui.component

import com.finpop.app.ui.FinPopColors
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

internal val TicketBlue = FinPopColors.Blue
internal val TicketInk = FinPopColors.Ink
internal val TicketLine = FinPopColors.Line
internal val TicketPaper = FinPopColors.PaleBlue
internal val TicketCorner = RoundedCornerShape(8.dp)
private val ActionCorner = RoundedCornerShape(5.dp)

@Composable
internal fun PopupTicketFrame(
    title: String,
    modifier: Modifier = Modifier,
    showNotches: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(modifier.shadow(14.dp, TicketCorner).clip(TicketCorner).background(FinPopColors.Cream)
        .semantics { paneTitle = title }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), content = content)
        if (showNotches) Canvas(Modifier.matchParentSize()) {
            val centerY = minOf(148.dp.toPx(), size.height * 0.55f)
            val radius = 9.dp.toPx()
            val shade = Color(0xFF565B6A)
            drawCircle(shade, radius, Offset(0f, centerY))
            drawCircle(shade, radius, Offset(size.width, centerY))
        }
    }
}

@Composable
internal fun TicketDialog(
    title: String,
    onClose: (() -> Unit)? = null,
    headerColor: Color = TicketBlue,
    dismissOnClickOutside: Boolean = false,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = { onClose?.invoke() },
        properties = DialogProperties(dismissOnBackPress = onClose != null, dismissOnClickOutside = onClose != null && dismissOnClickOutside,
            usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp), contentAlignment = Alignment.Center) {
            PopupTicketFrame(title, Modifier.widthIn(max = 348.dp).fillMaxWidth()) {
                Row(
                    Modifier.fillMaxWidth().background(headerColor).heightIn(min = 54.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, Modifier.weight(1f), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    headerAction?.invoke()
                    if (onClose != null) IconButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = "닫기" }) {
                        Box(Modifier.size(32.dp).background(FinPopColors.Cream, ActionCorner), contentAlignment = Alignment.Center) {
                            Text("×", color = TicketInk, fontSize = 25.sp)
                        }
                    }
                }
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    content()
                    HorizontalDivider(color = TicketLine)
                    Canvas(Modifier.size(27.dp, 13.dp)) {
                        var x = 0f
                        for (bar in listOf(2, 1, 3, 1, 2, 2, 1, 3)) {
                            drawRect(TicketInk, Offset(x, 0f), Size(bar.dp.toPx(), size.height))
                            x += (bar + 1).dp.toPx()
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TicketMessage(message: String) {
    Text(
        message, Modifier.fillMaxWidth().background(TicketPaper, ActionCorner)
            .border(1.dp, TicketLine, ActionCorner).padding(12.dp),
        color = TicketInk, fontSize = 17.sp, lineHeight = 25.sp,
    )
}

@Composable
internal fun TicketAction(
    label: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    enabled: Boolean = true,
    danger: Boolean = false,
    symbol: String? = null,
) {
    val tint = if (danger) Color(0xFFB91C1C) else TicketInk
    val outline = if (primary) TicketInk else if (danger) tint.copy(alpha = 0.35f) else TicketLine
    val modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    if (primary) {
        Button(
            onClick = onClick, modifier = modifier.shadow(2.dp, ActionCorner).border(2.dp, outline, ActionCorner),
            enabled = enabled, shape = ActionCorner,
            colors = ButtonDefaults.buttonColors(containerColor = if (danger) tint else TicketBlue, contentColor = Color.White),
        ) { Text(label, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold) }
    } else {
        TextButton(
            onClick = onClick, modifier = modifier.border(1.dp, outline, ActionCorner),
            enabled = enabled, shape = ActionCorner,
            colors = ButtonDefaults.textButtonColors(containerColor = if (danger) Color.White else TicketPaper, contentColor = tint),
        ) {
            if (symbol != null) {
                Text(symbol, Modifier.padding(end = 10.dp))
                Text(label, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("›")
            } else Text(label, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
    }
}
