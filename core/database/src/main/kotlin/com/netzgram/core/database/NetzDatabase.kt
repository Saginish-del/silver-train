package com.netzgram.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.Dispatchers

@Database(
    entities = [
        ChatEntity::class,
        MessageEntity::class,
        MessageEditHistoryEntity::class,
        UserEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class NetzDatabase : RoomDatabase() {
    abstract fun chatDao(): ChatDao
    abstract fun messageDao(): MessageDao
    abstract fun editHistoryDao(): MessageEditHistoryDao
    abstract fun userDao(): UserDao

    companion object {
        private const val DB_NAME = "netzgram_cache.db"

        /**
         * Non-destructive upgrade from v3 to v4.
         * Safely ensures Vault edit history table, added columns, and indices exist.
         */
        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                ensureColumn(db, "chats", "avatarFileId", "INTEGER")
                ensureColumn(db, "chats", "avatarLocalPath", "TEXT")
                ensureColumn(db, "chats", "avatarIsDownloaded", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "chats", "isArchived", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "chats", "folderIdsCsv", "TEXT NOT NULL DEFAULT ''")
                ensureColumn(db, "chats", "pinnedMessageId", "INTEGER")
                ensureColumn(db, "chats", "isBot", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "chats", "canSendMessages", "INTEGER NOT NULL DEFAULT 1")

                ensureColumn(db, "messages", "reactionsJson", "TEXT NOT NULL DEFAULT '[]'")
                ensureColumn(db, "messages", "editHistoryCount", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "messages", "mediaAlbumId", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "messages", "replyCount", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "messages", "canOpenComments", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "messages", "isPinned", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "messages", "viewCount", "INTEGER NOT NULL DEFAULT 0")
                ensureColumn(db, "messages", "forwardSenderName", "TEXT")
                ensureColumn(db, "messages", "captionEntitiesJson", "TEXT NOT NULL DEFAULT '[]'")

                ensureColumn(db, "users", "avatarFileId", "INTEGER")
                ensureColumn(db, "users", "avatarLocalPath", "TEXT")
                ensureColumn(db, "users", "avatarIsDownloaded", "INTEGER NOT NULL DEFAULT 0")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `message_edit_history` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`chatId` INTEGER NOT NULL, " +
                        "`messageId` INTEGER NOT NULL, " +
                        "`previousText` TEXT NOT NULL, " +
                        "`editedAtEpochSec` INTEGER NOT NULL)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_message_edit_history_chatId_messageId_editedAtEpochSec` " +
                        "ON `message_edit_history` (`chatId`, `messageId`, `editedAtEpochSec`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS " +
                        "`index_chats_isArchived_isPinned_chat_order_lastMessageDateEpochSec` " +
                        "ON `chats` (`isArchived`, `isPinned`, `chat_order`, `lastMessageDateEpochSec`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_chats_avatarFileId` ON `chats` (`avatarFileId`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_chatId_dateEpochSec_id` " +
                        "ON `messages` (`chatId`, `dateEpochSec`, `id`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_messages_isDeletedRemotely_dateEpochSec` " +
                        "ON `messages` (`isDeletedRemotely`, `dateEpochSec`)",
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_users_avatarFileId` ON `users` (`avatarFileId`)",
                )
            }
        }

        /**
         * Wave 7A migration (v4 -> v5).
         * New MessageBody variants (Poll, Contact, Location, Dice, Call, Service) and
         * Text.linkPreview are stored inside the existing JSON-encoded `messages.bodyJson` column
         * with backward-compatible defaults, so no SQL table changes are required and all cached
         * chats, Vault deleted messages, and edit history are preserved.
         */
        val MIGRATION_4_5: Migration = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Intentionally no-op: JSON payload evolution only, preserving all local data.
            }
        }

        private fun ensureColumn(
            db: SupportSQLiteDatabase,
            table: String,
            column: String,
            definition: String,
        ) {
            val exists = db.query("PRAGMA table_info(`$table`)").use { cursor ->
                val nameIdx = cursor.getColumnIndex("name")
                var found = false
                while (cursor.moveToNext()) {
                    if (nameIdx >= 0 && cursor.getString(nameIdx) == column) {
                        found = true
                        break
                    }
                }
                found
            }
            if (!exists) {
                db.execSQL("ALTER TABLE `$table` ADD COLUMN `$column` $definition")
            }
        }

        fun create(context: Context): NetzDatabase = Room.databaseBuilder(
            context.applicationContext,
            NetzDatabase::class.java,
            DB_NAME,
        )
            .setQueryCoroutineContext(Dispatchers.IO)
            .addMigrations(MIGRATION_3_4, MIGRATION_4_5)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
}
