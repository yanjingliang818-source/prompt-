package com.workflowai.gemora.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.workflowai.gemora.core.data.dao.BranchStateDao
import com.workflowai.gemora.core.data.dao.ConversationDao
import com.workflowai.gemora.core.data.dao.FoldStateDao
import com.workflowai.gemora.core.data.dao.MemoryDao
import com.workflowai.gemora.core.data.dao.MessageDao
import com.workflowai.gemora.core.data.dao.MoraDao
import com.workflowai.gemora.core.data.entity.BranchStateEntity
import com.workflowai.gemora.core.data.entity.ConversationEntity
import com.workflowai.gemora.core.data.entity.FoldStateEntity
import com.workflowai.gemora.core.data.entity.MemoryEntity
import com.workflowai.gemora.core.data.entity.MessageEntity
import com.workflowai.gemora.core.data.entity.MoraEntity

@Database(
    entities = [
        MoraEntity::class,
        ConversationEntity::class,
        MessageEntity::class,
        MemoryEntity::class,
        FoldStateEntity::class,
        BranchStateEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class GemoraDatabase : RoomDatabase() {
    abstract fun moraDao(): MoraDao
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun memoryDao(): MemoryDao
    abstract fun foldStateDao(): FoldStateDao
    abstract fun branchStateDao(): BranchStateDao

    companion object {
        const val FILE_NAME = "gemora-native.db"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS branch_states (
                        conversationId TEXT NOT NULL,
                        parentMessageId TEXT NOT NULL,
                        activeVersionId TEXT NOT NULL,
                        updatedAt INTEGER NOT NULL,
                        PRIMARY KEY (conversationId, parentMessageId)
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS index_branch_states_conversationId ON branch_states (conversationId)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE messages ADD COLUMN reasoningDurationMs INTEGER NOT NULL DEFAULT 0",
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN renderDocumentJson TEXT")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE moras ADD COLUMN avatarImagePath TEXT")
                db.execSQL("ALTER TABLE moras ADD COLUMN backgroundImagePath TEXT")
                db.execSQL("ALTER TABLE moras ADD COLUMN backgroundFocalX REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE moras ADD COLUMN backgroundFocalY REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE moras ADD COLUMN backgroundZoom REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE moras ADD COLUMN backgroundOpacity REAL NOT NULL DEFAULT 0.28")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE moras ADD COLUMN avatarFocalX REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE moras ADD COLUMN avatarFocalY REAL NOT NULL DEFAULT 0.5")
                db.execSQL("ALTER TABLE moras ADD COLUMN avatarZoom REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE moras ADD COLUMN assistantSurfaceOpacity REAL NOT NULL DEFAULT 0.92")
                db.execSQL(
                    "DELETE FROM branch_states WHERE conversationId IN " +
                        "(SELECT id FROM conversations WHERE NOT EXISTS " +
                        "(SELECT 1 FROM messages WHERE messages.conversationId = conversations.id))",
                )
                db.execSQL(
                    "DELETE FROM conversations WHERE NOT EXISTS " +
                        "(SELECT 1 FROM messages WHERE messages.conversationId = conversations.id)",
                )
            }
        }

        fun create(context: Context): GemoraDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                GemoraDatabase::class.java,
                FILE_NAME,
            )
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                )
                .build()
    }
}
