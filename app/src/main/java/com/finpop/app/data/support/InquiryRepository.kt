package com.finpop.app.data.support

import com.finpop.app.core.network.SupabaseProvider
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

internal object InquiryRepository {
    suspend fun submit(requestId: String, category: String, title: String, body: String) {
        val saved = SupabaseProvider.client.postgrest.rpc("submit_finpop_inquiry", buildJsonObject {
            put("p_request_id", requestId)
            put("p_category", category)
            put("p_title", title.trim())
            put("p_body", body.trim())
        }).decodeAs<String>()
        check(saved == requestId) { "INQUIRY_RESPONSE_MISMATCH" }
    }
}

internal fun inquiryError(message: String): String = when {
    "AUTH_REQUIRED" in message || "Authentication required" in message -> "로그인 상태를 확인한 뒤 다시 시도해 주세요."
    "INVALID_INQUIRY" in message -> "문의 유형과 제목 1~100자, 내용 1~500자를 확인해 주세요."
    "INQUIRY_REQUEST_CONFLICT" in message || "Inquiry request already used" in message -> "접수 정보가 달라졌어요. 내용을 확인한 뒤 다시 전송해 주세요."
    else -> "접수를 확인하지 못했어요. 다시 전송하면 같은 요청으로 결과를 확인합니다."
}
