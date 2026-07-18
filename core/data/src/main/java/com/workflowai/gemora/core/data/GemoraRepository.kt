package com.workflowai.gemora.core.data

import androidx.room.withTransaction
import com.workflowai.gemora.core.data.entity.BranchStateEntity
import com.workflowai.gemora.core.data.entity.ConversationEntity
import com.workflowai.gemora.core.data.entity.FoldStateEntity
import com.workflowai.gemora.core.data.entity.MemoryEntity
import com.workflowai.gemora.core.data.entity.MessageEntity
import com.workflowai.gemora.core.data.entity.MoraEntity
import kotlinx.coroutines.flow.Flow

/**
 * Database-facing repository. Persistence models deliberately remain independent from UI/domain
 * classes so schema evolution never forces Compose or parser models into Room.
 */
class GemoraRepository(private val database: GemoraDatabase) {
    fun observeMoras(): Flow<List<MoraEntity>> = database.moraDao().observeAll()
    fun observeMora(id: String): Flow<MoraEntity?> = database.moraDao().observe(id)
    fun observeConversation(id: String): Flow<ConversationEntity?> = database.conversationDao().observe(id)
    fun observeConversations(): Flow<List<ConversationEntity>> = database.conversationDao().observeAll()
    fun observeConversations(moraId: String): Flow<List<ConversationEntity>> =
        database.conversationDao().observeForMora(moraId)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        database.messageDao().observeForConversation(conversationId)

    fun observeAllMessages(): Flow<List<MessageEntity>> = database.messageDao().observeAll()

    fun observeMemories(moraId: String): Flow<List<MemoryEntity>> =
        database.memoryDao().observeEnabledForMora(moraId)

    fun observeFoldStates(messageId: String): Flow<List<FoldStateEntity>> =
        database.foldStateDao().observeForMessage(messageId)

    fun observeFoldStatesForConversation(conversationId: String): Flow<List<FoldStateEntity>> =
        database.foldStateDao().observeForConversation(conversationId)

    suspend fun getMora(id: String): MoraEntity? = database.moraDao().get(id)
    suspend fun getConversation(id: String): ConversationEntity? = database.conversationDao().get(id)
    suspend fun getMessage(id: String): MessageEntity? = database.messageDao().get(id)
    suspend fun getMessagesForConversation(conversationId: String): List<MessageEntity> =
        database.messageDao().getForConversation(conversationId)

    suspend fun saveMora(value: MoraEntity) = database.moraDao().upsert(value)
    suspend fun saveConversation(value: ConversationEntity) = database.conversationDao().upsert(value)
    suspend fun saveMessage(value: MessageEntity) = database.messageDao().upsert(value)
    suspend fun saveMemory(value: MemoryEntity) = database.memoryDao().upsert(value)
    suspend fun saveFoldState(value: FoldStateEntity) = database.foldStateDao().upsert(value)
    suspend fun saveBranchState(value: BranchStateEntity) = database.branchStateDao().upsert(value)
    suspend fun getBranchStates(conversationId: String): List<BranchStateEntity> =
        database.branchStateDao().getForConversation(conversationId)
    fun observeBranchStates(conversationId: String): Flow<List<BranchStateEntity>> =
        database.branchStateDao().observeForConversation(conversationId)

    suspend fun appendMessageAndSelect(value: MessageEntity) = database.withTransaction {
        database.messageDao().upsert(value)
        database.conversationDao().selectLeaf(value.conversationId, value.id, value.updatedAt)
    }

    /** Persists a draft conversation and its first user message as one visible operation. */
    suspend fun createConversationWithFirstMessage(
        conversation: ConversationEntity,
        message: MessageEntity,
    ) = database.withTransaction {
        require(conversation.id == message.conversationId)
        database.conversationDao().upsert(
            conversation.copy(
                selectedLeafMessageId = message.id,
                updatedAt = message.updatedAt,
            ),
        )
        database.messageDao().upsert(message)
    }

    suspend fun updateStreamingMessage(
        messageId: String,
        content: String,
        renderDocumentJson: String?,
        reasoning: String?,
        reasoningDurationMs: Long,
        status: String,
        updatedAt: Long,
    ) = database.messageDao().updateStream(
        messageId,
        content,
        renderDocumentJson,
        reasoning,
        reasoningDurationMs,
        status,
        updatedAt,
    )

    suspend fun selectedPath(conversationId: String): List<MessageEntity> {
        val conversation = database.conversationDao().get(conversationId) ?: return emptyList()
        val messages = database.messageDao().getForConversation(conversationId)
        return resolvePath(messages, conversation.selectedLeafMessageId)
    }

    suspend fun memoryContext(moraId: String, depth: Int): List<MemoryEntity> =
        database.memoryDao().getContext(moraId, depth.coerceIn(0, 30)).asReversed()

    suspend fun deleteConversation(id: String) = database.withTransaction {
        database.branchStateDao().clearConversation(id)
        database.conversationDao().delete(id)
    }

    /** Intentional product deletion; Room cascades only this product's own records. */
    suspend fun deleteMora(id: String) = database.withTransaction {
        val mora = database.moraDao().get(id)
        if (mora != null) database.moraDao().delete(mora)
    }

    suspend fun replaceLegacyMoraDefault(legacy: String, replacement: String) =
        database.moraDao().replaceDefaultModel(legacy, replacement)

    companion object {
        /** Returns root-to-leaf order and safely stops on missing parents or cycles. */
        fun resolvePath(messages: List<MessageEntity>, selectedLeafId: String?): List<MessageEntity> {
            if (messages.isEmpty()) return emptyList()
            val byId = messages.associateBy(MessageEntity::id)
            val leaf = selectedLeafId?.let(byId::get) ?: messages.maxByOrNull(MessageEntity::createdAt)
                ?: return emptyList()
            val reversed = ArrayList<MessageEntity>()
            val visited = HashSet<String>()
            var current: MessageEntity? = leaf
            while (current != null && visited.add(current.id)) {
                reversed += current
                current = current.parentId?.let(byId::get)
            }
            return reversed.asReversed()
        }
    }
}
