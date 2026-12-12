package com.sai.app.data.local

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sai.app.feature.chat.ChatMessage
import com.sai.app.feature.chat.ConversationContextSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.legacyChatDataStore by preferencesDataStore(name = "sai_chat_local")

@Serializable
data class SavedConversation(
    val id: String,
    val title: String,
    val updatedAt: Long,
    val messages: List<ChatMessage>,
    val contextSnapshot: ConversationContextSnapshot? = null
)

interface ChatHistoryStore {
    val messages: Flow<List<ChatMessage>>
    val conversations: Flow<List<SavedConversation>> get() = flowOf(emptyList())
    val activeConversationId: Flow<String?> get() = flowOf(null)

    suspend fun save(messages: List<ChatMessage>)
    suspend fun clear()

    suspend fun saveConversation(
        conversationId: String,
        title: String,
        messages: List<ChatMessage>,
        contextSnapshot: ConversationContextSnapshot? = null
    ) {
        save(messages)
    }

    suspend fun selectConversation(conversationId: String) = Unit
    suspend fun startNewConversation(newId: String) = Unit
    suspend fun deleteConversation(conversationId: String) = Unit
    suspend fun clearAll() {
        clear()
    }
}

private class ChatSqliteOpenHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DB_NAME,
    null,
    DB_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CONVERSATIONS (
                $COL_ID TEXT PRIMARY KEY,
                $COL_TITLE TEXT NOT NULL,
                $COL_UPDATED_AT INTEGER NOT NULL,
                $COL_MESSAGES_JSON TEXT NOT NULL,
                $COL_SNAPSHOT_JSON TEXT
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE INDEX IF NOT EXISTS idx_conversations_updated_at
            ON $TABLE_CONVERSATIONS($COL_UPDATED_AT DESC)
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_META (
                $COL_META_KEY TEXT PRIMARY KEY,
                $COL_META_VALUE TEXT
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    companion object {
        const val DB_NAME = "sai_chats.db"
        const val DB_VERSION = 1

        const val TABLE_CONVERSATIONS = "conversations"
        const val COL_ID = "id"
        const val COL_TITLE = "title"
        const val COL_UPDATED_AT = "updated_at"
        const val COL_MESSAGES_JSON = "messages_json"
        const val COL_SNAPSHOT_JSON = "context_snapshot_json"

        const val TABLE_META = "app_meta"
        const val COL_META_KEY = "meta_key"
        const val COL_META_VALUE = "meta_value"
    }
}

private class ChatSqliteCoordinator(context: Context) {
    private val appContext = context.applicationContext
    private val dbHelper = ChatSqliteOpenHelper(appContext)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()

    @Volatile
    private var initialized = false

    val conversationsFlow = MutableStateFlow<List<SavedConversation>>(emptyList())
    val activeIdFlow = MutableStateFlow<String?>(null)

    suspend fun ensureInitialized() {
        if (initialized) return
        mutex.withLock {
            if (initialized) return
            withContext(Dispatchers.IO) {
                migrateLegacyDataStoreIfNeeded()
                refreshFlowsLocked()
            }
            initialized = true
        }
    }

    suspend fun saveActive(messages: List<ChatMessage>) {
        ensureInitialized()
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val db = dbHelper.writableDatabase
                val activeId = getMetaLocked(db, META_ACTIVE_CONVERSATION_ID) ?: UUID.randomUUID().toString()
                setMetaLocked(db, META_ACTIVE_CONVERSATION_ID, activeId)
                if (messages.isEmpty()) {
                    db.delete(
                        ChatSqliteOpenHelper.TABLE_CONVERSATIONS,
                        "${ChatSqliteOpenHelper.COL_ID} = ?",
                        arrayOf(activeId)
                    )
                } else {
                    val existingSnapshot = getSnapshotLocked(db, activeId)
                    upsertConversationLocked(
                        db = db,
                        conversationId = activeId,
                        title = ChatLocalStore.deriveConversationTitle(messages),
                        messages = messages,
                        contextSnapshot = existingSnapshot
                    )
                }
                refreshFlowsLocked()
            }
        }
    }

    suspend fun saveConversation(
        conversationId: String,
        title: String,
        messages: List<ChatMessage>,
        contextSnapshot: ConversationContextSnapshot?
    ) {
        if (messages.isEmpty()) return
        ensureInitialized()
        val resolvedTitle = title.ifBlank { ChatLocalStore.deriveConversationTitle(messages) }
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val db = dbHelper.writableDatabase
                val preservedSnapshot = contextSnapshot ?: getSnapshotLocked(db, conversationId)
                db.beginTransaction()
                try {
                    upsertConversationLocked(
                        db = db,
                        conversationId = conversationId,
                        title = resolvedTitle,
                        messages = messages,
                        contextSnapshot = preservedSnapshot
                    )
                    setMetaLocked(db, META_ACTIVE_CONVERSATION_ID, conversationId)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                refreshFlowsLocked()
            }
        }
    }

    suspend fun selectConversation(conversationId: String) {
        ensureInitialized()
        mutex.withLock {
            withContext(Dispatchers.IO) {
                setMetaLocked(dbHelper.writableDatabase, META_ACTIVE_CONVERSATION_ID, conversationId)
                refreshFlowsLocked()
            }
        }
    }

    suspend fun startNewConversation(newId: String) {
        ensureInitialized()
        mutex.withLock {
            withContext(Dispatchers.IO) {
                setMetaLocked(dbHelper.writableDatabase, META_ACTIVE_CONVERSATION_ID, newId)
                refreshFlowsLocked()
            }
        }
    }

    suspend fun deleteConversation(conversationId: String) {
        ensureInitialized()
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val db = dbHelper.writableDatabase
                val currentActive = getMetaLocked(db, META_ACTIVE_CONVERSATION_ID)
                db.delete(
                    ChatSqliteOpenHelper.TABLE_CONVERSATIONS,
                    "${ChatSqliteOpenHelper.COL_ID} = ?",
                    arrayOf(conversationId)
                )
                if (currentActive == conversationId) {
                    val nextId = queryLatestConversationIdLocked(db) ?: UUID.randomUUID().toString()
                    setMetaLocked(db, META_ACTIVE_CONVERSATION_ID, nextId)
                }
                refreshFlowsLocked()
            }
        }
    }

    suspend fun clearActive() {
        ensureInitialized()
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val db = dbHelper.writableDatabase
                val activeId = getMetaLocked(db, META_ACTIVE_CONVERSATION_ID)
                if (activeId != null) {
                    db.delete(
                        ChatSqliteOpenHelper.TABLE_CONVERSATIONS,
                        "${ChatSqliteOpenHelper.COL_ID} = ?",
                        arrayOf(activeId)
                    )
                } else {
                    db.delete(ChatSqliteOpenHelper.TABLE_CONVERSATIONS, null, null)
                }
                setMetaLocked(db, META_ACTIVE_CONVERSATION_ID, UUID.randomUUID().toString())
                refreshFlowsLocked()
            }
        }
    }

    suspend fun clearAll() {
        ensureInitialized()
        mutex.withLock {
            withContext(Dispatchers.IO) {
                val db = dbHelper.writableDatabase
                db.beginTransaction()
                try {
                    db.delete(ChatSqliteOpenHelper.TABLE_CONVERSATIONS, null, null)
                    setMetaLocked(db, META_ACTIVE_CONVERSATION_ID, UUID.randomUUID().toString())
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                refreshFlowsLocked()
            }
        }
    }

    private suspend fun migrateLegacyDataStoreIfNeeded() {
        val db = dbHelper.writableDatabase
        if (getMetaLocked(db, META_MIGRATED_DATASTORE) == "1") return

        val prefs = runCatching { appContext.legacyChatDataStore.data.first() }.getOrNull()
        if (prefs != null) {
            val legacyMessagesKey = stringPreferencesKey("active_chat_messages_v1")
            val conversationsKey = stringPreferencesKey("saved_conversations_v2")
            val activeIdKey = stringPreferencesKey("active_conversation_id_v2")

            val rawList = prefs[conversationsKey]
            val rawLegacy = prefs[legacyMessagesKey]
            val legacyActiveId = prefs[activeIdKey]

            val migratedList: List<SavedConversation> = when {
                !rawList.isNullOrBlank() ->
                    runCatching { json.decodeFromString<List<SavedConversation>>(rawList) }
                        .getOrDefault(emptyList())
                !rawLegacy.isNullOrBlank() -> {
                    val msgs = runCatching { json.decodeFromString<List<ChatMessage>>(rawLegacy) }
                        .getOrDefault(emptyList())
                    if (msgs.isNotEmpty()) {
                        listOf(
                            SavedConversation(
                                id = "legacy-chat",
                                title = ChatLocalStore.deriveConversationTitle(msgs),
                                updatedAt = System.currentTimeMillis(),
                                messages = msgs
                            )
                        )
                    } else emptyList()
                }
                else -> emptyList()
            }

            db.beginTransaction()
            try {
                migratedList.forEach { conv ->
                    upsertConversationLocked(
                        db = db,
                        conversationId = conv.id,
                        title = conv.title,
                        messages = conv.messages,
                        contextSnapshot = conv.contextSnapshot,
                        updatedAt = conv.updatedAt
                    )
                }
                if (!legacyActiveId.isNullOrBlank()) {
                    setMetaLocked(db, META_ACTIVE_CONVERSATION_ID, legacyActiveId)
                }
                setMetaLocked(db, META_MIGRATED_DATASTORE, "1")
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            if (rawList != null || rawLegacy != null || legacyActiveId != null) {
                runCatching {
                    appContext.legacyChatDataStore.edit { editable ->
                        editable.remove(conversationsKey)
                        editable.remove(legacyMessagesKey)
                        editable.remove(activeIdKey)
                    }
                }
            }
        } else {
            setMetaLocked(db, META_MIGRATED_DATASTORE, "1")
        }
    }

    private fun refreshFlowsLocked() {
        val db = dbHelper.readableDatabase
        val list = mutableListOf<SavedConversation>()
        db.query(
            ChatSqliteOpenHelper.TABLE_CONVERSATIONS,
            arrayOf(
                ChatSqliteOpenHelper.COL_ID,
                ChatSqliteOpenHelper.COL_TITLE,
                ChatSqliteOpenHelper.COL_UPDATED_AT,
                ChatSqliteOpenHelper.COL_MESSAGES_JSON,
                ChatSqliteOpenHelper.COL_SNAPSHOT_JSON
            ),
            null,
            null,
            null,
            null,
            "${ChatSqliteOpenHelper.COL_UPDATED_AT} DESC"
        ).use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(ChatSqliteOpenHelper.COL_ID)
            val titleIdx = cursor.getColumnIndexOrThrow(ChatSqliteOpenHelper.COL_TITLE)
            val updatedIdx = cursor.getColumnIndexOrThrow(ChatSqliteOpenHelper.COL_UPDATED_AT)
            val msgsIdx = cursor.getColumnIndexOrThrow(ChatSqliteOpenHelper.COL_MESSAGES_JSON)
            val snapIdx = cursor.getColumnIndexOrThrow(ChatSqliteOpenHelper.COL_SNAPSHOT_JSON)
            while (cursor.moveToNext()) {
                val id = cursor.getString(idIdx)
                val title = cursor.getString(titleIdx)
                val updatedAt = cursor.getLong(updatedIdx)
                val msgsJson = cursor.getString(msgsIdx)
                val snapJson = cursor.getString(snapIdx)
                val messages = runCatching { json.decodeFromString<List<ChatMessage>>(msgsJson) }
                    .getOrDefault(emptyList())
                val snapshot = snapJson?.takeIf { it.isNotBlank() }?.let { raw ->
                    runCatching { json.decodeFromString<ConversationContextSnapshot>(raw) }.getOrNull()
                }
                list += SavedConversation(
                    id = id,
                    title = title,
                    updatedAt = updatedAt,
                    messages = messages,
                    contextSnapshot = snapshot
                )
            }
        }
        conversationsFlow.value = list
        activeIdFlow.value = getMetaLocked(db, META_ACTIVE_CONVERSATION_ID)
    }

    private fun upsertConversationLocked(
        db: SQLiteDatabase,
        conversationId: String,
        title: String,
        messages: List<ChatMessage>,
        contextSnapshot: ConversationContextSnapshot?,
        updatedAt: Long = System.currentTimeMillis()
    ) {
        val values = ContentValues().apply {
            put(ChatSqliteOpenHelper.COL_ID, conversationId)
            put(ChatSqliteOpenHelper.COL_TITLE, title)
            put(ChatSqliteOpenHelper.COL_UPDATED_AT, updatedAt)
            put(ChatSqliteOpenHelper.COL_MESSAGES_JSON, json.encodeToString(messages))
            put(
                ChatSqliteOpenHelper.COL_SNAPSHOT_JSON,
                contextSnapshot?.let { json.encodeToString(it) }
            )
        }
        db.insertWithOnConflict(
            ChatSqliteOpenHelper.TABLE_CONVERSATIONS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    private fun getSnapshotLocked(db: SQLiteDatabase, conversationId: String): ConversationContextSnapshot? {
        return db.query(
            ChatSqliteOpenHelper.TABLE_CONVERSATIONS,
            arrayOf(ChatSqliteOpenHelper.COL_SNAPSHOT_JSON),
            "${ChatSqliteOpenHelper.COL_ID} = ?",
            arrayOf(conversationId),
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                val raw = cursor.getString(0)
                if (!raw.isNullOrBlank()) {
                    runCatching { json.decodeFromString<ConversationContextSnapshot>(raw) }.getOrNull()
                } else null
            } else null
        }
    }

    private fun queryLatestConversationIdLocked(db: SQLiteDatabase): String? {
        return db.query(
            ChatSqliteOpenHelper.TABLE_CONVERSATIONS,
            arrayOf(ChatSqliteOpenHelper.COL_ID),
            null,
            null,
            null,
            null,
            "${ChatSqliteOpenHelper.COL_UPDATED_AT} DESC",
            "1"
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun getMetaLocked(db: SQLiteDatabase, key: String): String? {
        return db.query(
            ChatSqliteOpenHelper.TABLE_META,
            arrayOf(ChatSqliteOpenHelper.COL_META_VALUE),
            "${ChatSqliteOpenHelper.COL_META_KEY} = ?",
            arrayOf(key),
            null,
            null,
            null
        ).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }

    private fun setMetaLocked(db: SQLiteDatabase, key: String, value: String) {
        val values = ContentValues().apply {
            put(ChatSqliteOpenHelper.COL_META_KEY, key)
            put(ChatSqliteOpenHelper.COL_META_VALUE, value)
        }
        db.insertWithOnConflict(
            ChatSqliteOpenHelper.TABLE_META,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    companion object {
        private const val META_ACTIVE_CONVERSATION_ID = "active_conversation_id"
        private const val META_MIGRATED_DATASTORE = "migrated_from_datastore_v1"

        @Volatile
        private var instance: ChatSqliteCoordinator? = null

        fun getInstance(context: Context): ChatSqliteCoordinator {
            return instance ?: synchronized(this) {
                instance ?: ChatSqliteCoordinator(context).also { instance = it }
            }
        }
    }
}

/**
 * Local-first multi-conversation persistence backed by SQLite with automatic one-time
 * migration from legacy DataStore storage.
 */
class ChatLocalStore(context: Context) : ChatHistoryStore {
    private val coordinator = ChatSqliteCoordinator.getInstance(context)

    override val conversations: Flow<List<SavedConversation>> = flow {
        coordinator.ensureInitialized()
        emitAll(coordinator.conversationsFlow)
    }

    override val activeConversationId: Flow<String?> = flow {
        coordinator.ensureInitialized()
        emitAll(coordinator.activeIdFlow)
    }

    override val messages: Flow<List<ChatMessage>> = flow {
        coordinator.ensureInitialized()
        emitAll(
            combine(coordinator.conversationsFlow, coordinator.activeIdFlow) { list, activeId ->
                when {
                    activeId != null -> list.firstOrNull { it.id == activeId }?.messages.orEmpty()
                    else -> list.firstOrNull()?.messages.orEmpty()
                }
            }
        )
    }

    override suspend fun save(messages: List<ChatMessage>) {
        coordinator.saveActive(messages)
    }

    override suspend fun saveConversation(
        conversationId: String,
        title: String,
        messages: List<ChatMessage>,
        contextSnapshot: ConversationContextSnapshot?
    ) {
        coordinator.saveConversation(conversationId, title, messages, contextSnapshot)
    }

    override suspend fun selectConversation(conversationId: String) {
        coordinator.selectConversation(conversationId)
    }

    override suspend fun startNewConversation(newId: String) {
        coordinator.startNewConversation(newId)
    }

    override suspend fun deleteConversation(conversationId: String) {
        coordinator.deleteConversation(conversationId)
    }

    override suspend fun clear() {
        coordinator.clearActive()
    }

    override suspend fun clearAll() {
        coordinator.clearAll()
    }

    companion object {
        fun deriveConversationTitle(messages: List<ChatMessage>): String {
            val firstUserText = messages.firstOrNull { it.fromUser && it.text.isNotBlank() }?.text?.trim()
                ?: messages.firstOrNull { it.fromUser && it.documentAttachments.isNotEmpty() }
                    ?.documentAttachments?.firstOrNull()?.fileName
                ?: messages.firstOrNull { it.text.isNotBlank() }?.text?.trim()
                ?: return "New Chat"
            val singleLine = firstUserText.replace('\n', ' ').trim()
            return if (singleLine.length <= 42) singleLine else singleLine.take(40) + "…"
        }
    }
}
