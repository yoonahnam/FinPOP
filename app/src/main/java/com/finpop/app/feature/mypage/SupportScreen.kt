package com.finpop.app.feature.mypage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.data.support.InquiryRepository
import com.finpop.app.data.support.inquiryError
import com.finpop.app.ui.FinPopColors as C
import com.finpop.app.ui.component.TicketDialog
import com.finpop.app.ui.component.TicketMessage
import com.finpop.app.ui.component.TicketAction
import com.finpop.app.ui.component.MainAppBar
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val subjects = listOf("기능·콘텐츠 건의", "버그 및 오류 제보", "게임 룰·밸런스", "기타 문의")
private val corner = RoundedCornerShape(8.dp)

@Composable
internal fun SupportRoute(onBack: () -> Unit) {
    var category by rememberSaveable { mutableStateOf(subjects.first()) }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var requestId by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var requestContent by rememberSaveable { mutableStateOf<String?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    var failed by rememberSaveable { mutableStateOf(false) }
    var sent by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    fun edited() {
        if (failed) {
            failed = false
            error = null
        }
    }
    val valid = title.isNotBlank() && body.isNotBlank()
    BackHandler(enabled = sending) {}
    Column(Modifier.fillMaxSize().background(C.PaleBlue).safeDrawingPadding().imePadding()) {
        MainAppBar("Support", onMenuClick = null, onBack = onBack, backEnabled = !sending)
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Surface(color = C.Cream, shape = corner, border = BorderStroke(1.dp, C.Blue)) {
                Column {
                    Text("FINPOP  /  FEEDBACK PASS", Modifier.fillMaxWidth().background(C.Blue).padding(12.dp),
                        color = C.Cream, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("고객 문의 & 건의사항 접수", Modifier.padding(14.dp), color = C.Ink,
                        fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
            Text("문의 유형", fontWeight = FontWeight.Bold, color = C.Ink)
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                subjects.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { item ->
                            val active = item == category
                            Box(Modifier.weight(1f).fillMaxHeight().heightIn(min = 50.dp)
                                .background(if (active) C.Blue else C.Cream, corner)
                                .border(1.dp, if (active) C.DeepBlue else C.Line, corner)
                                .selectable(active, enabled = !sending, role = Role.RadioButton) {
                                    if (!active) { edited(); category = item }
                                }.padding(horizontal = 10.dp, vertical = 12.dp)) {
                                Text(if (active) "✓ $item" else item, color = if (active) C.Cream else C.Ink,
                                    fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().background(C.Cream, corner).border(1.dp, C.Line, corner).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("제목", color = C.Ink, fontWeight = FontWeight.Bold)
                OutlinedTextField(value = title, onValueChange = {
                    if (it.length <= 100) { edited(); title = it }
                }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !sending,
                    placeholder = { Text("예: 새로운 퀴즈 주제 제안") }, shape = corner)
                Row(Modifier.fillMaxWidth()) {
                    Text("문의 내용", Modifier.weight(1f), fontWeight = FontWeight.Bold, color = C.Ink)
                    Text("${body.length} / 500", color = C.Muted, fontSize = 13.sp)
                }
                OutlinedTextField(value = body, onValueChange = {
                    if (it.length <= 500) { edited(); body = it }
                }, modifier = Modifier.fillMaxWidth(), minLines = 5, maxLines = 9, enabled = !sending,
                    placeholder = { Text("의견을 자유롭게 적어 주세요. 오류가 발생한 화면과 상황을 알려 주시면 확인에 도움이 돼요.") },
                    shape = corner)
            }
            Column(Modifier.fillMaxWidth().background(C.LightBlue, corner).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text("문의 전 확인해 주세요", fontWeight = FontWeight.Bold, color = C.DeepBlue)
                Text("문의는 로그인한 계정으로 접수돼요. 비밀번호나 계좌번호 등 민감한 정보는 적지 마세요.",
                    color = C.Muted, fontSize = 14.sp)
            }
            if (failed) Text(error ?: "접수를 확인하지 못했어요. 다시 시도해 주세요.",
                color = MaterialTheme.colorScheme.error)
            Button(enabled = valid && !sending && !sent, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
                shape = corner, onClick = {
                    focus.clearFocus()
                    if (sending || sent) return@Button
                    val submittedCategory = category
                    val submittedTitle = title.trim()
                    val submittedBody = body.trim()
                    val fingerprint = listOf(submittedCategory, submittedTitle, submittedBody).joinToString("\u0000")
                    if (requestContent != null && requestContent != fingerprint) requestId = UUID.randomUUID().toString()
                    requestContent = fingerprint
                    val submittedId = requestId
                    sending = true
                    scope.launch {
                        try {
                            InquiryRepository.submit(submittedId, submittedCategory, submittedTitle, submittedBody)
                            failed = false
                            sent = true
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { failed = true; error = inquiryError(e.message.orEmpty()) }
                        finally { sending = false }
                    }
                }) {
                Text(when { sending -> "전송 중…"; failed -> "다시 전송하기"; else -> "문의 전송하기" },
                    fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (sent) TicketDialog("문의 접수 완료", onClose = onBack) {
        Text("문의가 접수됐어요", color = C.DeepBlue,
            fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
        TicketMessage("소중한 의견을 보내 주셔서 감사합니다.")
        TicketAction("마이페이지로 돌아가기", onBack, primary = true)
    }
}
