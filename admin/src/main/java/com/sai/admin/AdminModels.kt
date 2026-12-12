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
    val totalConversations: Int = 0,
    val totalMessages: Int = 0,
    val totalRequests: Int = 0,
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
data class AdminUserDto(
    val id: String = "",
    val email: String? = null,
    @SerialName("display_name") val displayName: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("last_sign_in_at") val lastSignInAt: String? = null,
    @SerialName("ecosystem_id") val ecosystemId: Int? = null,
    @SerialName("registration_order") val registrationOrder: Long? = null,
    @SerialName("conversation_count") val conversationCount: Int = 0,
    @SerialName("message_count") val messageCount: Int = 0
)

@Serializable
data class AdminModelArchitectureDto(
    val routerModel: String = "@cf/zai-org/glm-4.7-flash",
    val textAndDocumentModel: String = "@cf/google/gemma-4-26b-a4b-it",
    val visionModel: String = "@cf/meta/llama-4-scout-17b-16e-instruct",
    val imageStandardModel: String = "@cf/black-forest-labs/flux-2-klein-4b",
    val imageHighQualityModel: String = "black-forest-labs/flux-3-image-klein",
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
    val users: List<AdminUserDto> = emptyList(),
    val modelArchitecture: AdminModelArchitectureDto = AdminModelArchitectureDto(),
    val error: String? = null
)

@Serializable
data class AdminActionResponse(
    val success: Boolean = false,
    val error: String? = null,
    val worker: AdminWorkerDto? = null,
    val distribution: AdminDistributionDto? = null,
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

data class WorkerProbeState(
    val online: Boolean,
    val statusCode: Int,
    val latencyMs: Long,
    val message: String? = null
)
