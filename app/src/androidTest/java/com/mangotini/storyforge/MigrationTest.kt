package com.mangotini.storyforge

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.mangotini.storyforge.data.StoryDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs the real Room migration 2 -> 3 against a version 2 database built from the exported
 * 0.2.0 schema, then checks that existing stories, chapters, and beats keep their rows and
 * that the new craft-tool tables work.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        StoryDatabase::class.java
    )

    @Test
    fun migrate2To3_keepsExistingStoriesAndAddsCraftTables() {
        helper.createDatabase("story-forge-migration-test.db", 2).use { db ->
            db.execSQL(
                "INSERT INTO stories (id, title, premise, genre, tone, pov, tense, audience, setting, structure, " +
                    "targetChapters, wordsPerChapter, arcQuestion, arcWant, arcNeed, arcTheme, arcPromisedFeeling, " +
                    "arcMustBeTrue, summary, createdAt, updatedAt) VALUES (" +
                    "1, 'Old Story', 'An old premise', '', '', 'Third limited', 'Past', '', '', 'Seven-Point', " +
                    "2, 2500, '', '', '', '', '', '', 'Old summary', 100, 100)"
            )
            db.execSQL(
                "INSERT INTO chapters (id, storyId, number, title, pov, place, cast, purpose, beats, targetWords, " +
                    "subArcIds, steer, isFinished, createdAt, updatedAt) VALUES (" +
                    "10, 1, 1, 'Old Chapter', '', '', '', 'Old purpose', '', 2500, '', '', 0, 100, 100)"
            )
            db.execSQL(
                "INSERT INTO story_beats (id, storyId, position, title, purpose, chapterNumber, isSkipped) " +
                    "VALUES (20, 1, 0, 'Old Beat', 'Old beat purpose', 1, 0)"
            )
        }

        val migrated = helper.runMigrationsAndValidate(
            "story-forge-migration-test.db",
            3,
            true,
            StoryDatabase.MIGRATION_2_3
        )
        migrated.use { db ->
            db.query("SELECT title, summary FROM stories WHERE id = 1").use { cursor ->
                assertTrue("Old story row must survive the migration", cursor.moveToFirst())
                assertEquals("Old Story", cursor.getString(0))
                assertEquals("Old summary", cursor.getString(1))
            }
            db.query("SELECT title, purpose FROM chapters WHERE id = 10").use { cursor ->
                assertTrue("Old chapter row must survive the migration", cursor.moveToFirst())
                assertEquals("Old Chapter", cursor.getString(0))
                assertEquals("Old purpose", cursor.getString(1))
            }
            db.query("SELECT title, chapterNumber FROM story_beats WHERE id = 20").use { cursor ->
                assertTrue("Old beat row must survive the migration", cursor.moveToFirst())
                assertEquals("Old Beat", cursor.getString(0))
                assertEquals(1, cursor.getInt(1))
            }
            db.query("SELECT COUNT(*) FROM scene_plans").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            db.execSQL(
                "INSERT INTO scene_plans (storyId, chapterId, position, title, sceneGoal, sceneConflict, " +
                    "sceneSetback, sequelReaction, sequelDilemma, sequelDecision) VALUES (" +
                    "1, 10, 0, 'Scene', 'Goal', 'Conflict', 'Setback', 'Reaction', 'Dilemma', 'Decision')"
            )
            db.execSQL("INSERT INTO try_fail_goals (storyId, title, createdAt) VALUES (1, 'Goal', 100)")
            db.execSQL(
                "INSERT INTO try_fail_attempts (goalId, storyId, position, chapterId, attempt, outcome, createdAt) " +
                    "VALUES (1, 1, 0, 10, 'Try', 'Fail', 100)"
            )
            db.execSQL(
                "INSERT INTO story_promises (storyId, text, setupChapterId, payoffChapterId, createdAt) " +
                    "VALUES (1, 'A promise', 10, NULL, 100)"
            )
            db.query("SELECT COUNT(*) FROM scene_plans").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
            // MigrationTestHelper opens a raw connection, so enable foreign keys to check
            // the cascade and SET NULL rules that Room enforces in the app.
            db.execSQL("PRAGMA foreign_keys=ON")
            // Deleting the old chapter must cascade to scene plans and the promise setup, and
            // clear the attempt's chapter link while keeping the attempt.
            db.execSQL("DELETE FROM chapters WHERE id = 10")
            db.query("SELECT COUNT(*) FROM scene_plans").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            db.query("SELECT COUNT(*) FROM story_promises").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            db.query("SELECT chapterId FROM try_fail_attempts").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertTrue("Attempt chapter link must be cleared on chapter delete", cursor.isNull(0))
            }
        }
    }
}
