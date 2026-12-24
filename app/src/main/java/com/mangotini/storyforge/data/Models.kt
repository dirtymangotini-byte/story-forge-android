package com.mangotini.storyforge.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "stories")
data class Story(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String = "",
    val premise: String = "",
    val genre: String = "",
    val tone: String = "",
    val pov: String = "Third limited",
    val tense: String = "Past",
    val audience: String = "",
    val setting: String = "",
    val structure: String = "Three-Act",
    val targetChapters: Int = 12,
    val wordsPerChapter: Int = 2500,
    val arcQuestion: String = "",
    val arcWant: String = "",
    val arcNeed: String = "",
    val arcTheme: String = "",
    val arcPromisedFeeling: String = "",
    val arcMustBeTrue: String = "",
    val summary: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "characters",
    foreignKeys = [
        ForeignKey(
            entity = Story::class,
            parentColumns = ["id"],
            childColumns = ["storyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("storyId")]
)
data class CharacterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storyId: Long,
    val name: String,
    val role: String = "",
    val description: String = "",
    val want: String = "",
    val need: String = "",
    val secret: String = "",
    val alwaysInclude: Boolean = false
)

@Entity(
    tableName = "places",
    foreignKeys = [
        ForeignKey(
            entity = Story::class,
            parentColumns = ["id"],
            childColumns = ["storyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("storyId")]
)
data class PlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storyId: Long,
    val name: String,
    val description: String = "",
    val alwaysInclude: Boolean = false
)

@Entity(
    tableName = "sub_arcs",
    foreignKeys = [
        ForeignKey(
            entity = Story::class,
            parentColumns = ["id"],
            childColumns = ["storyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("storyId")]
)
data class SubArc(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storyId: Long,
    val kind: String = "Plot thread",
    val title: String,
    val want: String = "",
    val obstacle: String = "",
    val startState: String = "",
    val targetEndState: String = "",
    val startChapter: Int? = null,
    val endChapter: Int? = null
)

@Entity(
    tableName = "chapters",
    foreignKeys = [
        ForeignKey(
            entity = Story::class,
            parentColumns = ["id"],
            childColumns = ["storyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("storyId")]
)
data class Chapter(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storyId: Long,
    val number: Int,
    val title: String = "",
    val pov: String = "",
    val place: String = "",
    val cast: String = "",
    val purpose: String = "",
    val beats: String = "",
    val targetWords: Int = 0,
    val subArcIds: String = "",
    val steer: String = "",
    val isFinished: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chapter_drafts",
    foreignKeys = [
        ForeignKey(
            entity = Chapter::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ChapterDraft(
    @PrimaryKey val chapterId: Long,
    val text: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "chapter_versions",
    foreignKeys = [
        ForeignKey(
            entity = Chapter::class,
            parentColumns = ["id"],
            childColumns = ["chapterId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("chapterId")]
)
data class ChapterVersion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chapterId: Long,
    val number: Int,
    val kind: String,
    val text: String,
    val instruction: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val wordCount: Int = 0
)

@Entity(
    tableName = "continuity_entries",
    foreignKeys = [
        ForeignKey(
            entity = Story::class,
            parentColumns = ["id"],
            childColumns = ["storyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("storyId")]
)
data class ContinuityEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storyId: Long,
    val kind: String = "Fact",
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "story_beats",
    foreignKeys = [
        ForeignKey(
            entity = Story::class,
            parentColumns = ["id"],
            childColumns = ["storyId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("storyId")]
)
data class Beat(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val storyId: Long,
    val position: Int = 0,
    val title: String,
    val purpose: String = "",
    val chapterNumber: Int? = null,
    val isSkipped: Boolean = false
)

data class StoryDetail(
    val story: Story,
    val characters: List<CharacterEntity> = emptyList(),
    val places: List<PlaceEntity> = emptyList(),
    val subArcs: List<SubArc> = emptyList(),
    val chapters: List<Chapter> = emptyList(),
    val continuity: List<ContinuityEntry> = emptyList(),
    val beats: List<Beat> = emptyList()
)

object VersionKind {
    const val GENERATED = "Generated"
    const val REGENERATED = "Regenerated"
    const val CONTINUED = "Continued"
    const val REWRITTEN = "Rewritten"
    const val EDITED = "Edited"
    const val RESTORED = "Restored"
    const val STOPPED = "Stopped (partial)"
}

object ContinuityKinds {
    val ALL = listOf("Fact", "Name", "Object", "Promise")
}

object StoryChoices {
    val structures = listOf(
        "Three-Act",
        "Four-Act",
        "Hero's Journey",
        "Save the Cat",
        "Seven-Point",
        "Romance Beat Sheet",
        "Mystery / Thriller",
        "Slice of Life",
        "Freeform"
    )
    val povs = listOf(
        "Third limited",
        "First person",
        "Third omniscient",
        "Second person",
        "Multiple POV"
    )
    val tenses = listOf("Past", "Present")
    val subArcKinds = listOf("Plot thread", "Character arc", "Relationship", "Mystery", "Other")
}
