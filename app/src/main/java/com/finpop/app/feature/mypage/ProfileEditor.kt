package com.finpop.app.feature.mypage

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.util.Size
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.finpop.app.data.user.UserProfile
import com.finpop.app.data.user.UserRepository
import com.finpop.app.feature.home.playerCharacterPortrait
import com.finpop.app.ui.FinPopColors as C
import com.finpop.app.ui.component.TicketDialog
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val presets = mapOf("CHEESE" to "치즈", "CARAMEL" to "카라멜", "ONION" to "어니언")
private val avatarShape = RoundedCornerShape(12.dp)
private const val PHOTO = "photo:"

private fun avatarStore(context: Context) = context.getSharedPreferences("profile_avatars", Context.MODE_PRIVATE)
/** 서버에서 받기 전까지 보여줄 기기 캐시. 원본은 서버(users.avatar)에 있다. */
internal fun profileAvatar(context: Context, id: String) = avatarStore(context).getString(id, null) ?: "CHEESE"
internal fun cacheAvatar(context: Context, id: String, avatar: String) = avatarStore(context).edit().putString(id, avatar).apply()

private fun thumbnail(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val bitmap = if (Build.VERSION.SDK_INT >= 29) {
        resolver.loadThumbnail(uri, Size(320, 320), null)
    } else {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        options.inJustDecodeBounds = false
        while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 640) options.inSampleSize *= 2
        requireNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) })
    }
    val bytes = ByteArrayOutputStream()
    check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bytes))
    val jpeg = bytes.toByteArray()
    // 보내기 전에 실제로 열리는 이미지인지 한 번 더 확인 (서버는 JPEG 구조를 검사)
    checkNotNull(BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)) { "INVALID_AVATAR" }
    return PHOTO + Base64.encodeToString(jpeg, Base64.NO_WRAP)
}

@Composable
internal fun ProfileAvatar(avatar: String, modifier: Modifier = Modifier) {
    val image = remember(avatar) {
        if (!avatar.startsWith(PHOTO)) null else {
            val bytes = Base64.decode(avatar.removePrefix(PHOTO), Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        }
    }
    val frame = modifier.clip(avatarShape).background(C.LightBlue)
    if (image == null) Image(painterResource(playerCharacterPortrait(avatar)), "팝콘 프로필", frame.padding(4.dp))
    else Image(image, "내 사진", frame, contentScale = ContentScale.Crop)
}

internal fun randomNickname(): String {
    val adjective = listOf("바삭한", "신나는", "알뜰한", "고소한", "달콤한", "빛나는").random()
    val noun = listOf("팝콘", "주주", "부자", "치즈", "어니언", "카라멜").random()
    return adjective + noun + (10..99).random()
}

@Composable
internal fun EditProfileDialog(
    me: UserProfile, avatar: String, onDismiss: () -> Unit, onSaved: (UserProfile, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var nickname by rememberSaveable(me.id) { mutableStateOf(me.nickname) }
    var selected by rememberSaveable(me.id) { mutableStateOf(if (avatar.startsWith(PHOTO)) PHOTO else avatar) }
    var uri by rememberSaveable(me.id) { mutableStateOf<String?>(null) }
    var photo by remember(me.id) { mutableStateOf(avatar.takeIf { it.startsWith(PHOTO) }) }
    var saving by remember { mutableStateOf(false) }
    var reading by remember { mutableStateOf(uri != null) }
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(PickVisualMedia()) { result ->
        if (result != null) {
            reading = uri != result.toString()
            uri = result.toString()
            selected = PHOTO
            error = null
        }
    }
    LaunchedEffect(uri) {
        val source = uri ?: return@LaunchedEffect
        try {
            photo = withContext(Dispatchers.IO) { thumbnail(context, Uri.parse(source)) }
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) {
            selected = if (avatar.startsWith(PHOTO)) PHOTO else avatar
            uri = null
            error = "사진을 열지 못했어요. 다른 사진을 선택해 주세요."
        } finally { reading = false }
    }
    val busy = saving || reading
    val chosen = if (selected == PHOTO) photo ?: avatar else selected
    val name = nickname.trim()
    val count = name.codePointCount(0, name.length)
    val valid = name == me.nickname || (count in 2..8 && name.isNotBlank() && name.none { it.isISOControl() })
    val changed = name != me.nickname || chosen != avatar
    TicketDialog("프로필 & 닉네임 변경", onClose = if (saving) null else onDismiss) {
        ProfileAvatar(chosen, Modifier.size(88.dp).align(Alignment.CenterHorizontally))
        Text("프로필", color = C.Ink, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (presets + (PHOTO to "내 사진")).forEach { (id, label) ->
                val active = selected == id
                Column(Modifier.weight(1f).clip(avatarShape)
                    .background(if (active) C.LightBlue else C.PaleBlue)
                    .border(if (active) 2.dp else 1.dp, if (active) C.Blue else C.Line, avatarShape)
                    .clickable(enabled = !busy, role = Role.Button) {
                        if (id == PHOTO) picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
                        else selected = id
                    }.padding(vertical = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (id == PHOTO && photo == null) {
                        Box(Modifier.size(42.dp), contentAlignment = Alignment.Center) {
                            Text("+", color = C.Blue, fontSize = 26.sp)
                        }
                    } else ProfileAvatar(if (id == PHOTO) photo ?: avatar else id, Modifier.size(42.dp))
                    Text(label, color = if (active) C.DeepBlue else C.Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        if (reading) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("닉네임 (2~8자)", Modifier.weight(1f), color = C.Ink, fontWeight = FontWeight.Bold)
            Text("$count/8", color = C.Muted, fontSize = 12.sp)
            TextButton(enabled = !busy, onClick = {
                nickname = randomNickname()
                error = null
            }) { Text("랜덤") }
        }
        OutlinedTextField(value = nickname, onValueChange = {
            nickname = it
            error = null
        }, enabled = !busy, singleLine = true, isError = !valid,
            modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(6.dp),
            trailingIcon = {
                if (nickname.isNotEmpty()) TextButton(enabled = !busy, onClick = { nickname = "" }) { Text("지우기", fontSize = 12.sp) }
            })
        if (!valid) Text("닉네임은 2~8자로 입력해 주세요.", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
        else if (name != me.nickname) Text("닉네임 형식이 올바릅니다.", color = C.Blue, fontSize = 13.sp)
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.weight(1f)) { Text("취소") }
            Button(modifier = Modifier.weight(1.6f), enabled = valid && changed && !busy, onClick = {
                saving = true
                error = null
                scope.launch {
                    try {
                        val (updated, saved) = UserRepository.updateProfile(name, chosen)
                        cacheAvatar(context, me.id, saved)
                        onSaved(updated, saved)
                    } catch (e: CancellationException) { throw e }
                    catch (e: Exception) {
                        val code = e.message.orEmpty()
                        error = when {
                            "INVALID_NICKNAME" in code -> "닉네임은 2~8자로 입력해 주세요."
                            "INVALID_AVATAR" in code -> "사진을 저장하지 못했어요. 다른 사진을 선택해 주세요."
                            else -> "저장하지 못했어요. 인터넷 연결을 확인해 주세요."
                        }
                    }
                    finally { saving = false }
                }
            }) { Text(if (saving) "저장 중…" else "변경 완료") }
        }
    }
}
