package com.sai.admin

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.android.Android
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.net.URLEncoder

interface AdminApiGateway {
    suspend fun fetchOverview(baseUrl: String): AdminOverviewResponse
    suspend fun addOrUpdateWorker(baseUrl: String, payload: AddWorkerPayload): AdminWorkerDto
    suspend fun toggleWorkerActive(baseUrl: String, workerId: String, isActive: Boolean): AdminWorkerDto?
    suspend fun testWorker(baseUrl: String, workerUrl: String): WorkerProbeState
    suspend fun deleteWorker(baseUrl: String, workerId: String)
    suspend fun updateDistribution(baseUrl: String, payload: UpdateDistributionPayload): AdminDistributionDto
    suspend fun assignUserEcosystem(baseUrl: String, userId: String, ecosystemId: Int)
    suspend fun banUser(baseUrl: String, userId: String, email: String, reason: String)
    suspend fun unbanUser(baseUrl: String, userId: String)
    suspend fun fetchUserConversations(baseUrl: String, userId: String): List<AdminUserConversationDto>
    suspend fun deleteUser(baseUrl: String, userId: String)
    suspend fun updateAppConfig(baseUrl: String, config: AdminAppConfigDto): AdminAppConfigDto
    suspend fun resolveReport(baseUrl: String, reportId: String, status: String): AdminReportDto?
}

class AdminApiClient(
    private val tokenProvider: suspend (Boolean) -> String?,
    engine: HttpClientEngine? = null
) : AdminApiGateway {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        encodeDefaults = true
    }

    private val client: HttpClient = (engine?.let { HttpClient(it) } ?: HttpClient(Android)).config {
        install(ContentNegotiation) {
            json(this@AdminApiClient.json)
        }
        install(HttpTimeout) {
            connectTimeoutMillis = 15_000L
            requestTimeoutMillis = 30_000L
            socketTimeoutMillis = 30_000L
        }
    }

    override suspend fun fetchOverview(baseUrl: String): AdminOverviewResponse {
        val target = normalizeBase(baseUrl)
        val resp = authorizedGet("$target/v1/admin/overview")
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminOverviewResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed == null || !parsed.success) {
            throw IllegalStateException(parsed?.error ?: "فشل تحميل لوحة المالك (HTTP ${resp.status.value})")
        }
        return parsed
    }

    override suspend fun addOrUpdateWorker(baseUrl: String, payload: AddWorkerPayload): AdminWorkerDto {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/workers",
            json.encodeToString(AddWorkerPayload.serializer(), payload)
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed == null || !parsed.success) {
            throw IllegalStateException(parsed?.error ?: "تعذر حفظ الووركر (HTTP ${resp.status.value})")
        }
        return parsed.worker ?: AdminWorkerDto(
            name = payload.name,
            workerUrl = payload.workerUrl,
            ecosystemId = payload.ecosystemId,
            maxUsers = payload.maxUsers,
            notes = payload.notes
        )
    }

    override suspend fun toggleWorkerActive(
        baseUrl: String,
        workerId: String,
        isActive: Boolean
    ): AdminWorkerDto? {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/workers/toggle",
            json.encodeToString(ToggleWorkerPayload.serializer(), ToggleWorkerPayload(workerId, isActive))
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed?.success == false) {
            throw IllegalStateException(parsed?.error ?: "تعذر تحديث حالة الووركر (HTTP ${resp.status.value})")
        }
        return parsed?.worker
    }

    override suspend fun testWorker(baseUrl: String, workerUrl: String): WorkerProbeState {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/workers/test",
            json.encodeToString(TestWorkerPayload.serializer(), TestWorkerPayload(workerUrl))
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed == null) {
            return WorkerProbeState(
                online = false,
                statusCode = resp.status.value,
                latencyMs = 0L,
                message = parsed?.error ?: "HTTP ${resp.status.value}"
            )
        }
        return WorkerProbeState(
            online = parsed.online,
            statusCode = parsed.statusCode,
            latencyMs = parsed.latencyMs,
            message = parsed.error
        )
    }

    override suspend fun deleteWorker(baseUrl: String, workerId: String) {
        val target = normalizeBase(baseUrl)
        val encoded = URLEncoder.encode(workerId, "UTF-8")
        val resp = authorizedDelete("$target/v1/admin/workers/$encoded")
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed?.success == false) {
            throw IllegalStateException(parsed?.error ?: "تعذر حذف الووركر (HTTP ${resp.status.value})")
        }
    }

    override suspend fun updateDistribution(
        baseUrl: String,
        payload: UpdateDistributionPayload
    ): AdminDistributionDto {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/distribution",
            json.encodeToString(UpdateDistributionPayload.serializer(), payload)
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed == null || !parsed.success) {
            throw IllegalStateException(parsed?.error ?: "تعذر تحديث التوزيع (HTTP ${resp.status.value})")
        }
        return parsed.distribution ?: AdminDistributionDto(
            routingMode = payload.routingMode,
            defaultMaxUsersPerWorker = payload.defaultMaxUsersPerWorker,
            ecosystemCount = payload.ecosystemCount
        )
    }

    override suspend fun assignUserEcosystem(baseUrl: String, userId: String, ecosystemId: Int) {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/users/assign",
            json.encodeToString(
                AssignUserEcosystemPayload.serializer(),
                AssignUserEcosystemPayload(userId = userId, ecosystemId = ecosystemId)
            )
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed?.success == false) {
            throw IllegalStateException(parsed?.error ?: "تعذر نقل المستخدم للمنظومة (HTTP ${resp.status.value})")
        }
    }

    override suspend fun banUser(baseUrl: String, userId: String, email: String, reason: String) {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/users/ban",
            json.encodeToString(BanUserPayload.serializer(), BanUserPayload(userId = userId, email = email, reason = reason))
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed?.success == false) {
            throw IllegalStateException(parsed?.error ?: "تعذر حظر المستخدم (HTTP ${resp.status.value})")
        }
    }

    override suspend fun unbanUser(baseUrl: String, userId: String) {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/users/unban",
            json.encodeToString(UnbanUserPayload.serializer(), UnbanUserPayload(userId = userId))
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed?.success == false) {
            throw IllegalStateException(parsed?.error ?: "تعذر إلغاء حظر المستخدم (HTTP ${resp.status.value})")
        }
    }

    override suspend fun fetchUserConversations(
        baseUrl: String,
        userId: String
    ): List<AdminUserConversationDto> {
        val target = normalizeBase(baseUrl)
        val encoded = URLEncoder.encode(userId, "UTF-8")
        val resp = authorizedGet("$target/v1/admin/users/$encoded/conversations")
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed == null || !parsed.success) {
            throw IllegalStateException(parsed?.error ?: "تعذر جلب محادثات المستخدم (HTTP ${resp.status.value})")
        }
        return parsed.conversations
    }

    override suspend fun deleteUser(baseUrl: String, userId: String) {
        val target = normalizeBase(baseUrl)
        val encoded = URLEncoder.encode(userId, "UTF-8")
        val resp = authorizedDelete("$target/v1/admin/users/$encoded")
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed?.success == false) {
            throw IllegalStateException(parsed?.error ?: "تعذر حذف الحساب (HTTP ${resp.status.value})")
        }
    }

    override suspend fun updateAppConfig(baseUrl: String, config: AdminAppConfigDto): AdminAppConfigDto {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/app-config",
            json.encodeToString(AdminAppConfigDto.serializer(), config)
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed?.success == false) {
            throw IllegalStateException(parsed?.error ?: "تعذر تحديث إعدادات التطبيق (HTTP ${resp.status.value})")
        }
        return parsed?.appConfig ?: config
    }

    override suspend fun resolveReport(
        baseUrl: String,
        reportId: String,
        status: String
    ): AdminReportDto? {
        val target = normalizeBase(baseUrl)
        val resp = authorizedPost(
            "$target/v1/admin/reports/resolve",
            json.encodeToString(ResolveReportPayload.serializer(), ResolveReportPayload(reportId, status))
        )
        val raw = resp.bodyAsText()
        val parsed = runCatching { json.decodeFromString(AdminActionResponse.serializer(), raw) }.getOrNull()
        if (!resp.status.isSuccess() || parsed?.success == false) {
            throw IllegalStateException(parsed?.error ?: "تعذر تحديث حالة البلاغ (HTTP ${resp.status.value})")
        }
        return parsed?.report
    }

    private suspend fun authorizedGet(url: String): HttpResponse {
        var token = requireToken(false)
        var resp = client.get(url) { header(HttpHeaders.Authorization, "Bearer $token") }
        if (resp.status.value == 401) {
            token = requireToken(true)
            resp = client.get(url) { header(HttpHeaders.Authorization, "Bearer $token") }
        }
        return resp
    }

    private suspend fun authorizedPost(url: String, body: String): HttpResponse {
        var token = requireToken(false)
        var resp = client.post(url) {
            contentType(ContentType.Application.Json)
            header(HttpHeaders.Authorization, "Bearer $token")
            setBody(body)
        }
        if (resp.status.value == 401) {
            token = requireToken(true)
            resp = client.post(url) {
                contentType(ContentType.Application.Json)
                header(HttpHeaders.Authorization, "Bearer $token")
                setBody(body)
            }
        }
        return resp
    }

    private suspend fun authorizedDelete(url: String): HttpResponse {
        var token = requireToken(false)
        var resp = client.delete(url) { header(HttpHeaders.Authorization, "Bearer $token") }
        if (resp.status.value == 401) {
            token = requireToken(true)
            resp = client.delete(url) { header(HttpHeaders.Authorization, "Bearer $token") }
        }
        return resp
    }

    private suspend fun requireToken(forceRefresh: Boolean): String {
        return tokenProvider(forceRefresh)?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("الجلسة غير نشطة أو غير مصرح بها.")
    }

    private fun normalizeBase(baseUrl: String): String {
        val cleaned = AdminConfig.normalizeGatewayUrl(baseUrl)
            ?: throw IllegalArgumentException("أدخل رابط بوابة صحيح يبدأ بـ https://")
        return cleaned
    }
}
