package com.sai.app.domain.auth

import kotlinx.coroutines.flow.Flow

sealed interface AuthSessionState {
    data object Initializing : AuthSessionState

    data class Authenticated(
        val userId: String,
        val email: String?,
        val displayName: String?
    ) : AuthSessionState

    data object Unauthenticated : AuthSessionState

    data class RefreshError(val message: String) : AuthSessionState
}

interface AuthRepository {
    val sessionState: Flow<AuthSessionState>
    suspend fun signInWithGoogle()
    suspend fun signOut()
    suspend fun refreshSession()
    suspend fun currentAccessToken(): String?
    fun isConfigured(): Boolean
    suspend fun deleteAccountData(): Result<Unit> = Result.success(Unit)
}
