package com.mangotini.storyforge.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface StoryDao {
    @Query("SELECT * FROM stories ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<Story>>

    @Query("SELECT * FROM stories WHERE id = :id")
    fun observe(id: Long): Flow<Story?>

    @Query("SELECT * FROM stories WHERE id = :id")
    suspend fun get(id: Long): Story?

    @Insert
    suspend fun insert(story: Story): Long

    @Update
    suspend fun update(story: Story)

    @Query("DELETE FROM stories WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface CharacterDao {
    @Query("SELECT * FROM characters WHERE storyId = :storyId ORDER BY id ASC")
    fun observe(storyId: Long): Flow<List<CharacterEntity>>

    @Query("SELECT * FROM characters WHERE storyId = :storyId ORDER BY id ASC")
    suspend fun getForStory(storyId: Long): List<CharacterEntity>

    @Insert
    suspend fun insert(item: CharacterEntity): Long

    @Update
    suspend fun update(item: CharacterEntity)

    @Query("DELETE FROM characters WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places WHERE storyId = :storyId ORDER BY id ASC")
    fun observe(storyId: Long): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places WHERE storyId = :storyId ORDER BY id ASC")
    suspend fun getForStory(storyId: Long): List<PlaceEntity>

    @Insert
    suspend fun insert(item: PlaceEntity): Long

    @Update
    suspend fun update(item: PlaceEntity)

    @Query("DELETE FROM places WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface SubArcDao {
    @Query("SELECT * FROM sub_arcs WHERE storyId = :storyId ORDER BY id ASC")
    fun observe(storyId: Long): Flow<List<SubArc>>

    @Query("SELECT * FROM sub_arcs WHERE storyId = :storyId ORDER BY id ASC")
    suspend fun getForStory(storyId: Long): List<SubArc>

    @Insert
    suspend fun insert(item: SubArc): Long

    @Update
    suspend fun update(item: SubArc)

    @Query("DELETE FROM sub_arcs WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ChapterDao {
    @Query("SELECT * FROM chapters WHERE storyId = :storyId ORDER BY number ASC")
    fun observeByStory(storyId: Long): Flow<List<Chapter>>

    @Query("SELECT * FROM chapters WHERE storyId = :storyId ORDER BY number ASC")
    suspend fun getByStory(storyId: Long): List<Chapter>

    @Query("SELECT * FROM chapters WHERE id = :id")
    fun observe(id: Long): Flow<Chapter?>

    @Query("SELECT * FROM chapters WHERE id = :id")
    suspend fun get(id: Long): Chapter?

    @Query("SELECT * FROM chapters WHERE storyId = :storyId AND number = :number LIMIT 1")
    suspend fun getByNumber(storyId: Long, number: Int): Chapter?

    @Query("SELECT MAX(number) FROM chapters WHERE storyId = :storyId")
    suspend fun maxNumber(storyId: Long): Int?

    @Insert
    suspend fun insert(chapter: Chapter): Long

    @Update
    suspend fun update(chapter: Chapter)

    @Query("DELETE FROM chapters WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE chapters SET steer = :steer, updatedAt = :now WHERE id = :id")
    suspend fun updateSteer(id: Long, steer: String, now: Long)

    @Query("UPDATE chapters SET isFinished = :finished, updatedAt = :now WHERE id = :id")
    suspend fun setFinished(id: Long, finished: Boolean, now: Long)
}

@Dao
interface ChapterDraftDao {
    @Query("SELECT * FROM chapter_drafts WHERE chapterId = :chapterId")
    fun observe(chapterId: Long): Flow<ChapterDraft?>

    @Query("SELECT * FROM chapter_drafts WHERE chapterId = :chapterId")
    suspend fun get(chapterId: Long): ChapterDraft?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(draft: ChapterDraft)
}

@Dao
interface ChapterVersionDao {
    @Query("SELECT * FROM chapter_versions WHERE chapterId = :chapterId ORDER BY number DESC")
    fun observe(chapterId: Long): Flow<List<ChapterVersion>>

    @Query("SELECT * FROM chapter_versions WHERE chapterId = :chapterId ORDER BY number ASC")
    suspend fun getForChapter(chapterId: Long): List<ChapterVersion>

    @Query("SELECT * FROM chapter_versions WHERE id = :id")
    suspend fun get(id: Long): ChapterVersion?

    @Query("SELECT * FROM chapter_versions WHERE chapterId = :chapterId ORDER BY number DESC LIMIT 1")
    suspend fun getLatest(chapterId: Long): ChapterVersion?

    @Query("SELECT MAX(number) FROM chapter_versions WHERE chapterId = :chapterId")
    suspend fun maxNumber(chapterId: Long): Int?

    @Insert
    suspend fun insert(version: ChapterVersion): Long
}

@Dao
interface ContinuityDao {
    @Query("SELECT * FROM continuity_entries WHERE storyId = :storyId ORDER BY createdAt DESC, id DESC")
    fun observe(storyId: Long): Flow<List<ContinuityEntry>>

    @Query("SELECT * FROM continuity_entries WHERE storyId = :storyId ORDER BY createdAt DESC, id DESC")
    suspend fun getForStory(storyId: Long): List<ContinuityEntry>

    @Insert
    suspend fun insert(entry: ContinuityEntry): Long

    @Update
    suspend fun update(entry: ContinuityEntry)

    @Delete
    suspend fun delete(entry: ContinuityEntry)
}

@Dao
interface BeatDao {
    @Query("SELECT * FROM story_beats WHERE storyId = :storyId ORDER BY position ASC, id ASC")
    fun observe(storyId: Long): Flow<List<Beat>>

    @Query("SELECT * FROM story_beats WHERE storyId = :storyId ORDER BY position ASC, id ASC")
    suspend fun getForStory(storyId: Long): List<Beat>

    @Query("SELECT * FROM story_beats WHERE id = :id")
    suspend fun get(id: Long): Beat?

    @Insert
    suspend fun insert(beat: Beat): Long

    @Insert
    suspend fun insertAll(beats: List<Beat>)

    @Update
    suspend fun update(beat: Beat)

    @Query("DELETE FROM story_beats WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM story_beats WHERE storyId = :storyId")
    suspend fun deleteForStory(storyId: Long)

    @Query("UPDATE story_beats SET chapterNumber = NULL WHERE storyId = :storyId AND chapterNumber = :number")
    suspend fun clearChapter(storyId: Long, number: Int)

    @Query("UPDATE story_beats SET chapterNumber = chapterNumber - 1 WHERE storyId = :storyId AND chapterNumber > :number")
    suspend fun shiftChaptersDown(storyId: Long, number: Int)
}

@Database(
    entities = [
        Story::class,
        CharacterEntity::class,
        PlaceEntity::class,
        SubArc::class,
        Chapter::class,
        ChapterDraft::class,
        ChapterVersion::class,
        ContinuityEntry::class,
        Beat::class
    ],
    version = 2,
    exportSchema = false
)
abstract class StoryDatabase : RoomDatabase() {
    abstract fun storyDao(): StoryDao
    abstract fun characterDao(): CharacterDao
    abstract fun placeDao(): PlaceDao
    abstract fun subArcDao(): SubArcDao
    abstract fun chapterDao(): ChapterDao
    abstract fun chapterDraftDao(): ChapterDraftDao
    abstract fun chapterVersionDao(): ChapterVersionDao
    abstract fun continuityDao(): ContinuityDao
    abstract fun beatDao(): BeatDao

    companion object {
        /** Adds the story_beats table. Existing stories keep every row; they start with no beats. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `story_beats` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`storyId` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`purpose` TEXT NOT NULL, " +
                        "`chapterNumber` INTEGER, " +
                        "`isSkipped` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`storyId`) REFERENCES `stories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_story_beats_storyId` ON `story_beats` (`storyId`)"
                )
            }
        }

        fun create(context: Context): StoryDatabase =
            Room.databaseBuilder(context.applicationContext, StoryDatabase::class.java, "story-forge.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
