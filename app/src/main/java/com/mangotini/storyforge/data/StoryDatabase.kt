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

@Dao
interface ScenePlanDao {
    @Query("SELECT * FROM scene_plans WHERE storyId = :storyId ORDER BY position ASC, id ASC")
    fun observe(storyId: Long): Flow<List<ScenePlan>>

    @Query("SELECT * FROM scene_plans WHERE storyId = :storyId ORDER BY position ASC, id ASC")
    suspend fun getForStory(storyId: Long): List<ScenePlan>

    @Insert
    suspend fun insert(item: ScenePlan): Long

    @Update
    suspend fun update(item: ScenePlan)

    @Query("DELETE FROM scene_plans WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface TryFailDao {
    @Query("SELECT * FROM try_fail_goals WHERE storyId = :storyId ORDER BY createdAt ASC, id ASC")
    fun observeGoals(storyId: Long): Flow<List<TryFailGoal>>

    @Query("SELECT * FROM try_fail_goals WHERE storyId = :storyId ORDER BY createdAt ASC, id ASC")
    suspend fun getGoalsForStory(storyId: Long): List<TryFailGoal>

    @Insert
    suspend fun insertGoal(goal: TryFailGoal): Long

    @Update
    suspend fun updateGoal(goal: TryFailGoal)

    @Query("DELETE FROM try_fail_goals WHERE id = :id")
    suspend fun deleteGoal(id: Long)

    @Query("SELECT * FROM try_fail_attempts WHERE storyId = :storyId ORDER BY position ASC, id ASC")
    fun observeAttempts(storyId: Long): Flow<List<TryFailAttempt>>

    @Query("SELECT * FROM try_fail_attempts WHERE storyId = :storyId ORDER BY position ASC, id ASC")
    suspend fun getAttemptsForStory(storyId: Long): List<TryFailAttempt>

    @Query("SELECT MAX(position) FROM try_fail_attempts WHERE goalId = :goalId")
    suspend fun maxAttemptPosition(goalId: Long): Int?

    @Insert
    suspend fun insertAttempt(attempt: TryFailAttempt): Long

    @Update
    suspend fun updateAttempt(attempt: TryFailAttempt)

    @Query("DELETE FROM try_fail_attempts WHERE id = :id")
    suspend fun deleteAttempt(id: Long)
}

@Dao
interface PromiseDao {
    @Query("SELECT * FROM story_promises WHERE storyId = :storyId ORDER BY createdAt ASC, id ASC")
    fun observe(storyId: Long): Flow<List<StoryPromise>>

    @Query("SELECT * FROM story_promises WHERE storyId = :storyId ORDER BY createdAt ASC, id ASC")
    suspend fun getForStory(storyId: Long): List<StoryPromise>

    @Insert
    suspend fun insert(item: StoryPromise): Long

    @Update
    suspend fun update(item: StoryPromise)

    @Delete
    suspend fun delete(item: StoryPromise)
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
        Beat::class,
        ScenePlan::class,
        TryFailGoal::class,
        TryFailAttempt::class,
        StoryPromise::class
    ],
    version = 3,
    exportSchema = true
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
    abstract fun scenePlanDao(): ScenePlanDao
    abstract fun tryFailDao(): TryFailDao
    abstract fun promiseDao(): PromiseDao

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

        /** Adds the scene-and-sequel, try-fail, and promise tables. Existing stories keep every row. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `scene_plans` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`storyId` INTEGER NOT NULL, " +
                        "`chapterId` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`sceneGoal` TEXT NOT NULL, " +
                        "`sceneConflict` TEXT NOT NULL, " +
                        "`sceneSetback` TEXT NOT NULL, " +
                        "`sequelReaction` TEXT NOT NULL, " +
                        "`sequelDilemma` TEXT NOT NULL, " +
                        "`sequelDecision` TEXT NOT NULL, " +
                        "FOREIGN KEY(`storyId`) REFERENCES `stories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_plans_storyId` ON `scene_plans` (`storyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scene_plans_chapterId` ON `scene_plans` (`chapterId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `try_fail_goals` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`storyId` INTEGER NOT NULL, " +
                        "`title` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`storyId`) REFERENCES `stories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_try_fail_goals_storyId` ON `try_fail_goals` (`storyId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `try_fail_attempts` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`goalId` INTEGER NOT NULL, " +
                        "`storyId` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "`chapterId` INTEGER, " +
                        "`attempt` TEXT NOT NULL, " +
                        "`outcome` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`goalId`) REFERENCES `try_fail_goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`storyId`) REFERENCES `stories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`chapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_try_fail_attempts_goalId` ON `try_fail_attempts` (`goalId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_try_fail_attempts_storyId` ON `try_fail_attempts` (`storyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_try_fail_attempts_chapterId` ON `try_fail_attempts` (`chapterId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `story_promises` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`storyId` INTEGER NOT NULL, " +
                        "`text` TEXT NOT NULL, " +
                        "`setupChapterId` INTEGER NOT NULL, " +
                        "`payoffChapterId` INTEGER, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`storyId`) REFERENCES `stories`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`setupChapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`payoffChapterId`) REFERENCES `chapters`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )"
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_story_promises_storyId` ON `story_promises` (`storyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_story_promises_setupChapterId` ON `story_promises` (`setupChapterId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_story_promises_payoffChapterId` ON `story_promises` (`payoffChapterId`)")
            }
        }

        fun create(context: Context): StoryDatabase =
            Room.databaseBuilder(context.applicationContext, StoryDatabase::class.java, "story-forge.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()
    }
}
