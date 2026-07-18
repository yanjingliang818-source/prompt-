package com.workflowai.gemora.core.data.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(tableName = "moras")
data class MoraEntity(
    @androidx.room.PrimaryKey val id: String,
    val name: String,
    val description: String,
    val prompt: String,
    val intro: String = "",
    val category: String = "未分类",
    val tagsJson: String = "[]",
    val avatar: String? = null,
    /** Relative path under the app-private Mora media directory. */
    val avatarImagePath: String? = null,
    /** Non-destructive crop state for the product avatar. */
    val avatarFocalX: Float = 0.5f,
    val avatarFocalY: Float = 0.5f,
    val avatarZoom: Float = 1f,
    /** Relative path under the app-private Mora media directory. */
    val backgroundImagePath: String? = null,
    /** Normalized focal point used when the background is rendered on different screens. */
    val backgroundFocalX: Float = 0.5f,
    val backgroundFocalY: Float = 0.5f,
    val backgroundZoom: Float = 1f,
    /** Image visibility only. Structural UI surfaces are never affected by this value. */
    val backgroundOpacity: Float = 0.28f,
    /** Opacity of the assistant's outer response surface only. */
    val assistantSurfaceOpacity: Float = 0.92f,
    val accentStart: String = "#C7C2CE",
    val accentEnd: String = "#8A83DA",
    val defaultModel: String = "deepseek-v4-pro",
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "conversations",
    foreignKeys = [
        ForeignKey(
            entity = MoraEntity::class,
            parentColumns = ["id"],
            childColumns = ["moraId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("moraId"), Index("updatedAt")],
)
data class ConversationEntity(
    @androidx.room.PrimaryKey val id: String,
    val moraId: String,
    val title: String,
    val modelOverride: String? = null,
    val selectedLeafMessageId: String? = null,
    val memoryEnabled: Boolean = false,
    val memoryDepth: Int = 6,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index("conversationId"),
        Index("parentId"),
        Index(value = ["conversationId", "createdAt"]),
    ],
)
data class MessageEntity(
    @androidx.room.PrimaryKey val id: String,
    val conversationId: String,
    val parentId: String? = null,
    val role: String,
    val content: String,
    /** Canonical, type-tagged RenderDocument JSON; never raw SSE or HTML. */
    val renderDocumentJson: String? = null,
    val reasoning: String? = null,
    val reasoningDurationMs: Long = 0L,
    val model: String? = null,
    val status: String = "complete",
    val branchOrdinal: Int = 0,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "memories",
    foreignKeys = [
        ForeignKey(
            entity = MoraEntity::class,
            parentColumns = ["id"],
            childColumns = ["moraId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("moraId"), Index("conversationId"), Index("createdAt")],
)
data class MemoryEntity(
    @androidx.room.PrimaryKey val id: String,
    val moraId: String,
    val conversationId: String? = null,
    val content: String,
    val kind: String = "manual",
    val enabled: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long,
)

@Entity(
    tableName = "fold_states",
    primaryKeys = ["messageId", "nodeId"],
    foreignKeys = [
        ForeignKey(
            entity = MessageEntity::class,
            parentColumns = ["id"],
            childColumns = ["messageId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("messageId")],
)
data class FoldStateEntity(
    val messageId: String,
    val nodeId: String,
    val expanded: Boolean,
    val updatedAt: Long,
)

/** Persists which version is active in a branch group across app restarts. */
@Entity(
    tableName = "branch_states",
    primaryKeys = ["conversationId", "parentMessageId"],
    indices = [Index("conversationId")],
)
data class BranchStateEntity(
    val conversationId: String,
    val parentMessageId: String,
    val activeVersionId: String,
    val updatedAt: Long,
)
