package com.mangotini.storyforge.data

import androidx.room.withTransaction
import com.mangotini.storyforge.core.BeatSheetOps
import com.mangotini.storyforge.core.StructureTemplates
import com.mangotini.storyforge.core.TextUtils
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class StoryRepository(private val db: StoryDatabase) {

    fun observeStories(): Flow<List<Story>> = db.storyDao().observeAll()

    private data class WritingExtras(
        val continuity: List<ContinuityEntry>,
        val beats: List<Beat>,
        val scenePlans: List<ScenePlan>,
        val tryFailGoals: List<TryFailGoal>,
        val tryFailAttempts: List<TryFailAttempt>
    )

    fun observeStoryDetail(storyId: Long): Flow<StoryDetail?> {
        val base = combine(
            db.storyDao().observe(storyId),
            db.characterDao().observe(storyId),
            db.placeDao().observe(storyId),
            db.subArcDao().observe(storyId),
            db.chapterDao().observeByStory(storyId)
        ) { story, characters, places, subArcs, chapters ->
            if (story == null) {
                null
            } else {
                StoryDetail(
                    story = story,
                    characters = characters,
                    places = places,
                    subArcs = subArcs,
                    chapters = chapters,
                    continuity = emptyList()
                )
            }
        }
        val extras = combine(
            db.continuityDao().observe(storyId),
            db.beatDao().observe(storyId),
            db.scenePlanDao().observe(storyId),
            db.tryFailDao().observeGoals(storyId),
            db.tryFailDao().observeAttempts(storyId)
        ) { continuity, beats, scenePlans, goals, attempts ->
            WritingExtras(continuity, beats, scenePlans, goals, attempts)
        }
        return combine(
            base,
            extras,
            db.promiseDao().observe(storyId)
        ) { detail, writing, promises ->
            detail?.copy(
                continuity = writing.continuity,
                beats = writing.beats,
                scenePlans = writing.scenePlans,
                tryFailGoals = writing.tryFailGoals,
                tryFailAttempts = writing.tryFailAttempts,
                promises = promises
            )
        }
    }

    suspend fun storyDetailOnce(storyId: Long): StoryDetail? {
        val story = db.storyDao().get(storyId) ?: return null
        return StoryDetail(
            story = story,
            characters = db.characterDao().getForStory(storyId),
            places = db.placeDao().getForStory(storyId),
            subArcs = db.subArcDao().getForStory(storyId),
            chapters = db.chapterDao().getByStory(storyId),
            continuity = db.continuityDao().getForStory(storyId),
            beats = db.beatDao().getForStory(storyId),
            scenePlans = db.scenePlanDao().getForStory(storyId),
            tryFailGoals = db.tryFailDao().getGoalsForStory(storyId),
            tryFailAttempts = db.tryFailDao().getAttemptsForStory(storyId),
            promises = db.promiseDao().getForStory(storyId)
        )
    }

    suspend fun getStory(storyId: Long): Story? = db.storyDao().get(storyId)

    suspend fun createStory(story: Story, chapterCount: Int): Long {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val id = db.storyDao().insert(
                story.copy(
                    title = story.title.trim().ifBlank { "Untitled story" },
                    createdAt = now,
                    updatedAt = now
                )
            )
            val targetWords = story.wordsPerChapter.coerceIn(200, 20_000)
            repeat(chapterCount.coerceIn(0, 200)) { index ->
                db.chapterDao().insert(
                    Chapter(
                        storyId = id,
                        number = index + 1,
                        targetWords = targetWords,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }
            StructureTemplates.byKey(story.structure)?.let { template ->
                if (template.beats.isNotEmpty()) {
                    db.beatDao().insertAll(
                        template.beats.mapIndexed { position, seed ->
                            Beat(
                                storyId = id,
                                position = position,
                                title = seed.title,
                                purpose = seed.purpose
                            )
                        }
                    )
                }
            }
            id
        }
    }

    suspend fun updateStory(story: Story) {
        val previous = db.storyDao().get(story.id)
        db.withTransaction {
            db.storyDao().update(
                story.copy(
                    title = story.title.trim().ifBlank { "Untitled story" },
                    updatedAt = System.currentTimeMillis()
                )
            )
            // Changing the structure in Edit details loads that structure's beat sheet template.
            if (previous != null && previous.structure != story.structure) {
                val template = StructureTemplates.byKey(story.structure)
                if (template != null) {
                    db.beatDao().deleteForStory(story.id)
                    insertTemplateBeats(story.id, template.beats)
                }
            }
        }
    }

    private suspend fun insertTemplateBeats(storyId: Long, seeds: List<com.mangotini.storyforge.core.BeatSeed>) {
        if (seeds.isEmpty()) return
        db.beatDao().insertAll(
            seeds.mapIndexed { position, seed ->
                Beat(storyId = storyId, position = position, title = seed.title, purpose = seed.purpose)
            }
        )
    }

    suspend fun updateSummary(storyId: Long, summary: String) {
        val story = db.storyDao().get(storyId) ?: return
        db.storyDao().update(story.copy(summary = summary, updatedAt = System.currentTimeMillis()))
    }

    suspend fun deleteStory(storyId: Long) {
        db.storyDao().delete(storyId)
    }

    // ---- Story bible ----

    suspend fun saveCharacter(item: CharacterEntity) {
        if (item.id == 0L) db.characterDao().insert(item) else db.characterDao().update(item)
    }

    suspend fun deleteCharacter(id: Long) = db.characterDao().delete(id)

    suspend fun savePlace(item: PlaceEntity) {
        if (item.id == 0L) db.placeDao().insert(item) else db.placeDao().update(item)
    }

    suspend fun deletePlace(id: Long) = db.placeDao().delete(id)

    suspend fun saveSubArc(item: SubArc) {
        if (item.id == 0L) db.subArcDao().insert(item) else db.subArcDao().update(item)
    }

    suspend fun deleteSubArc(id: Long) = db.subArcDao().delete(id)

    // ---- Continuity ----

    suspend fun saveContinuity(item: ContinuityEntry) {
        if (item.id == 0L) db.continuityDao().insert(item) else db.continuityDao().update(item)
    }

    suspend fun deleteContinuity(item: ContinuityEntry) = db.continuityDao().delete(item)

    // ---- Beat sheet ----

    /** Replaces the story's beats with a built-in template and stores the chosen template on the story. */
    suspend fun applyBeatTemplate(storyId: Long, templateKey: String) {
        val template = StructureTemplates.byKey(templateKey) ?: return
        db.withTransaction {
            val story = db.storyDao().get(storyId) ?: return@withTransaction
            db.beatDao().deleteForStory(storyId)
            insertTemplateBeats(storyId, template.beats)
            db.storyDao().update(
                story.copy(structure = template.key, updatedAt = System.currentTimeMillis())
            )
        }
    }

    suspend fun addBeat(storyId: Long, title: String, purpose: String): Long {
        val nextPosition = (db.beatDao().getForStory(storyId).maxOfOrNull { it.position } ?: -1) + 1
        return db.beatDao().insert(
            Beat(
                storyId = storyId,
                position = nextPosition,
                title = title.trim(),
                purpose = purpose.trim()
            )
        )
    }

    suspend fun saveBeat(beat: Beat) {
        if (beat.id == 0L) {
            db.beatDao().insert(beat)
        } else {
            db.beatDao().update(beat)
        }
    }

    suspend fun deleteBeat(id: Long) = db.beatDao().delete(id)

    suspend fun moveBeat(storyId: Long, beatId: Long, delta: Int) {
        db.withTransaction {
            val beats = db.beatDao().getForStory(storyId)
            BeatSheetOps.move(beats, beatId, delta).forEach { beat ->
                db.beatDao().update(beat)
            }
        }
    }

    // ---- Scene and sequel plans ----

    suspend fun saveScenePlan(plan: ScenePlan) {
        if (plan.id == 0L) {
            val nextPosition = (db.scenePlanDao().getForStory(plan.storyId).maxOfOrNull { it.position } ?: -1) + 1
            db.scenePlanDao().insert(plan.copy(position = nextPosition))
        } else {
            db.scenePlanDao().update(plan)
        }
    }

    suspend fun deleteScenePlan(id: Long) = db.scenePlanDao().delete(id)

    // ---- Try-fail cycles ----

    suspend fun saveTryFailGoal(goal: TryFailGoal) {
        if (goal.id == 0L) db.tryFailDao().insertGoal(goal) else db.tryFailDao().updateGoal(goal)
    }

    suspend fun deleteTryFailGoal(id: Long) = db.tryFailDao().deleteGoal(id)

    suspend fun saveTryFailAttempt(attempt: TryFailAttempt) {
        if (attempt.id == 0L) {
            val nextPosition = (db.tryFailDao().maxAttemptPosition(attempt.goalId) ?: -1) + 1
            db.tryFailDao().insertAttempt(attempt.copy(position = nextPosition))
        } else {
            db.tryFailDao().updateAttempt(attempt)
        }
    }

    suspend fun deleteTryFailAttempt(id: Long) = db.tryFailDao().deleteAttempt(id)

    // ---- Promise and payoff register ----

    suspend fun savePromise(item: StoryPromise) {
        if (item.id == 0L) db.promiseDao().insert(item) else db.promiseDao().update(item)
    }

    suspend fun deletePromise(item: StoryPromise) = db.promiseDao().delete(item)

    // ---- Chapters ----

    suspend fun addChapter(storyId: Long): Long {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val story = db.storyDao().get(storyId) ?: return@withTransaction 0L
            val nextNumber = (db.chapterDao().maxNumber(storyId) ?: 0) + 1
            db.chapterDao().insert(
                Chapter(
                    storyId = storyId,
                    number = nextNumber,
                    targetWords = story.wordsPerChapter.coerceIn(200, 20_000),
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun updateChapterTarget(chapter: Chapter) {
        db.chapterDao().update(chapter.copy(updatedAt = System.currentTimeMillis()))
    }

    suspend fun updateChapterSteer(chapterId: Long, steer: String) {
        db.chapterDao().updateSteer(chapterId, steer, System.currentTimeMillis())
    }

    suspend fun setChapterFinished(chapterId: Long, finished: Boolean) {
        db.chapterDao().setFinished(chapterId, finished, System.currentTimeMillis())
    }

    suspend fun deleteChapter(chapterId: Long) {
        db.withTransaction {
            val chapter = db.chapterDao().get(chapterId) ?: return@withTransaction
            db.chapterDao().delete(chapterId)
            // Beats mapped to the deleted chapter become unmapped; higher mappings move down one.
            db.beatDao().clearChapter(chapter.storyId, chapter.number)
            db.beatDao().shiftChaptersDown(chapter.storyId, chapter.number)
            val remaining = db.chapterDao().getByStory(chapter.storyId)
            remaining.forEachIndexed { index, item ->
                val wanted = index + 1
                if (item.number != wanted) {
                    db.chapterDao().update(item.copy(number = wanted, updatedAt = System.currentTimeMillis()))
                }
            }
        }
    }

    suspend fun getChapter(chapterId: Long): Chapter? = db.chapterDao().get(chapterId)

    fun observeChapter(chapterId: Long): Flow<Chapter?> = db.chapterDao().observe(chapterId)

    // ---- Drafts, versions, finishes ----

    fun observeDraft(chapterId: Long): Flow<ChapterDraft?> = db.chapterDraftDao().observe(chapterId)

    fun observeVersions(chapterId: Long): Flow<List<ChapterVersion>> =
        db.chapterVersionDao().observe(chapterId)

    suspend fun getDraftText(chapterId: Long): String = db.chapterDraftDao().get(chapterId)?.text ?: ""

    suspend fun latestVersionForChapter(chapterId: Long): ChapterVersion? =
        db.chapterVersionDao().getLatest(chapterId)

    suspend fun saveDraft(chapterId: Long, text: String) {
        db.chapterDraftDao().upsert(ChapterDraft(chapterId, text, System.currentTimeMillis()))
    }

    suspend fun saveVersion(
        chapterId: Long,
        text: String,
        kind: String,
        instruction: String = ""
    ): ChapterVersion = db.withTransaction {
        val nextNumber = (db.chapterVersionDao().maxNumber(chapterId) ?: 0) + 1
        val version = ChapterVersion(
            chapterId = chapterId,
            number = nextNumber,
            kind = kind,
            text = text,
            instruction = instruction.trim(),
            createdAt = System.currentTimeMillis(),
            wordCount = TextUtils.countWords(text)
        )
        val id = db.chapterVersionDao().insert(version)
        db.chapterDraftDao().upsert(ChapterDraft(chapterId, text, System.currentTimeMillis()))
        version.copy(id = id)
    }

    suspend fun restoreVersion(chapterId: Long, versionId: Long): ChapterVersion? {
        val old = db.chapterVersionDao().get(versionId) ?: return null
        if (old.chapterId != chapterId) return null
        return saveVersion(
            chapterId = chapterId,
            text = old.text,
            kind = VersionKind.RESTORED,
            instruction = "Restored from version ${old.number}"
        )
    }

    suspend fun latestTextForChapter(chapterId: Long): String {
        val draft = db.chapterDraftDao().get(chapterId)
        if (draft != null && draft.text.isNotBlank()) return draft.text
        return db.chapterVersionDao().getLatest(chapterId)?.text ?: ""
    }

    suspend fun finishChapterWithSummary(chapterId: Long, storyId: Long, summary: String) {
        db.withTransaction {
            db.chapterDao().setFinished(chapterId, true, System.currentTimeMillis())
            val story = db.storyDao().get(storyId) ?: return@withTransaction
            db.storyDao().update(
                story.copy(summary = summary, updatedAt = System.currentTimeMillis())
            )
        }
    }
}
