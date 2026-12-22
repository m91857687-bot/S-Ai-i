package com.sai.admin

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class DistributionRoutingMode(val apiValue: String) {
    USER_QUOTA_SLOT("user_quota_slot"),
    ROUND_ROBIN("round_robin"),
    FAILOVER_ONLY("failover_only");

    companion object {
        fun fromApi(raw: String?): DistributionRoutingMode {
            return entries.firstOrNull { it.apiValue.equals(raw?.trim(), ignoreCase = true) }
                ?: USER_QUOTA_SLOT
        }
    }
}

@Serializable
data class AdminStatsDto(
    val totalUsers: Int = 0,
    val activeUsers24h: Int = 0,
    val activeUsers7d: Int = 0,
    val bannedUsersCount: Int = 0,
    val totalConversations: Int = 0,
    val totalMessages: Int = 0,
    val totalRequests: Int = 0,
    val failedRequests24h: Int = 0,
    val openReportsCount: Int = 0,
    val activeWorkersCount: Int = 0,
    val ecosystemUserCounts: Map<String, Int> = emptyMap()
)

@Serializable
data class AdminWorkerDto(
    val id: String = "",
    val name: String = "",
    @SerialName("worker_url") val workerUrl: String = "",
    @SerialName("ecosystem_id") val ecosystemId: Int = 1,
    @SerialName("max_users") val maxUsers: Int = 30,
    @SerialName("is_active") val isActive: Boolean = true,
    val notes: String = "",
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class AdminDistributionDto(
    @SerialName("routing_mode") val routingMode: String = "user_quota_slot",
    @SerialName("default_max_users_per_worker") val defaultMaxUsersPerWorker: Int = 30,
    @SerialName("ecosystem_count") val ecosystemCount: Int = 3
)

@Serializable
data class AdminAppConfigDto(
    @SerialName("maintenance_mode") val maintenanceMode: Boolean = false,
    @SerialName("maintenance_message") val maintenanceMessage: String = "التطبيق تحت الصيانة حاليًا، يرجى المحاولة بعد قليل.",
    @SerialName("allow_image_gen") val allowImageGen: Boolean = true,
    @SerialName("allow_web_search") val allowWebSearch: Boolean = true,
    @SerialName("allow_file_gen") val allowFileGen: Boolean = true,
    @SerialName("allow_voice") val allowVoice: Boolean = true,
    @SerialName("global_notice") val globalNotice: String = ""
)

@Serializable
data class AdminUserDto(
    val id: String = "",
    val email: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("last_sign_in_at") val lastSignInAt: String? = null,
    @SerialName("ecosystem_id") val ecosystemId: Int? = null,
    @SerialName("registration_order") val registrationOrder: Long? = null,
    @SerialName("conversation_count") val conversationCount: Int = 0,
    @SerialName("message_count") val messageCount: Int = 0,
    @SerialName("request_count") val requestCount: Int = 0,
    @SerialName("is_banned") val isBanned: Boolean = false,
    @SerialName("ban_reason") val banReason: String = "",
    @SerialName("banned_at") val bannedAt: String? = null
)

@Serializable
data class AdminActivityDto(
    @SerialName("request_id") val requestId: String = "",
    @SerialName("owner_id") val ownerId: String = "",
    @SerialName("user_email") val userEmail: String = "",
    val endpoint: String = "/v1/orchestrate",
    val status: String = "COMPLETED",
    @SerialName("error_message") val errorMessage: String? = null,
    @SerialName("task_summary") val taskSummary: String = "",
    @SerialName("models_used") val modelsUsed: List<String> = emptyList(),
    @SerialName("auto_routes") val autoRoutes: List<String> = emptyList(),
    @SerialName("elapsed_ms") val elapsedMs: Long = 0L,
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class AdminReportDto(
    val id: String = "",
    @SerialName("owner_id") val ownerId: String = "",
    @SerialName("user_email") val userEmail: String = "",
    @SerialName("conversation_id") val conversationId: String? = null,
    @SerialName("message_id") val messageId: String? = null,
    val reason: String = "",
    val details: String = "",
    @SerialName("message_excerpt") val messageExcerpt: String = "",
    val status: String = "open",
    @SerialName("resolved_by") val resolvedBy: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("resolved_at") val resolvedAt: String? = null
)

@Serializable
data class AdminMessagePreviewDto(
    val role: String = "user",
    val text: String = "",
    @SerialName("created_at") val createdAt: String? = null
)

@Serializable
data class AdminUserConversationDto(
    val id: String = "",
    val title: String = "",
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("message_count") val messageCount: Int = 0,
    @SerialName("recent_messages") val recentMessages: List<AdminMessagePreviewDto> = emptyList()
)

@Serializable
data class AdminModelArchitectureDto(
    val routerModel: String = "@cf/zai-org/glm-4.7-flash",
    val textAndDocumentModel: String = "@cf/google/gemma-4-26b-a4b-it",
    val visionModel: String = "@cf/meta/llama-4-scout-17b-16e-instruct",
    val imageStandardModel: String = "@cf/black-forest-labs/flux-2-klein-4b",
    val imageHighQualityModel: String = "@cf/black-forest-labs/flux-2-klein-9b",
    val speechModel: String = "@cf/openai/whisper-large-v3-turbo",
    val ecosystemsCount: Int = 3
)

@Serializable
data class AdminOverviewResponse(
    val success: Boolean = false,
    val ownerEmail: String? = null,
    val stats: AdminStatsDto = AdminStatsDto(),
    val workers: List<AdminWorkerDto> = emptyList(),
    val distribution: AdminDistributionDto? = null,
    val appConfig: AdminAppConfigDto = AdminAppConfigDto(),
    val users: List<AdminUserDto> = emptyList(),
    val recentActivity: List<AdminActivityDto> = emptyList(),
    val reports: List<AdminReportDto> = emptyList(),
    val modelArchitecture: AdminModelArchitectureDto = AdminModelArchitectureDto(),
    val error: String? = null
)

@Serializable
data class AdminActionResponse(
    val success: Boolean = false,
    val error: String? = null,
    val worker: AdminWorkerDto? = null,
    val distribution: AdminDistributionDto? = null,
    val appConfig: AdminAppConfigDto? = null,
    val report: AdminReportDto? = null,
    val conversations: List<AdminUserConversationDto> = emptyList(),
    val banned: Boolean? = null,
    val online: Boolean = false,
    val statusCode: Int = 0,
    val latencyMs: Long = 0L
)

@Serializable
data class AddWorkerPayload(
    val name: String,
    val workerUrl: String,
    val ecosystemId: Int,
    val maxUsers: Int,
    val notes: String = ""
)

@Serializable
data class ToggleWorkerPayload(
    val workerId: String,
    val isActive: Boolean
)

@Serializable
data class TestWorkerPayload(
    val workerUrl: String
)

@Serializable
data class UpdateDistributionPayload(
    val routingMode: String,
    val defaultMaxUsersPerWorker: Int,
    val ecosystemCount: Int
)

@Serializable
data class AssignUserEcosystemPayload(
    val userId: String,
    val ecosystemId: Int
)

@Serializable
data class BanUserPayload(
    val userId: String,
    val email: String = "",
    val reason: String = ""
)

@Serializable
data class UnbanUserPayload(
    val userId: String
)

@Serializable
data class ResolveReportPayload(
    val reportId: String,
    val status: String
)

data class WorkerProbeState(
    val online: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String? = null
)
