package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.Beat

/** One beat in a built-in beat sheet, with a plain-English purpose. */
data class BeatSeed(val title: String, val purpose: String)

/** A selectable beat sheet template. [key] matches the values in StoryChoices.structures. */
data class BeatSheetTemplate(
    val id: String,
    val key: String,
    val displayName: String,
    val summary: String,
    val source: String,
    val beats: List<BeatSeed>
)

/**
 * Built-in beat sheets from published story-craft practice. The README cites every source.
 * Slice of Life and Freeform are open templates with no single published beat sheet claimed.
 */
object StructureTemplates {

    val all: List<BeatSheetTemplate> = listOf(
        BeatSheetTemplate(
            id = "three_act",
            key = "Three-Act",
            displayName = "Three-Act",
            summary = "Setup, confrontation, and resolution with two plot points and a midpoint turn.",
            source = "Syd Field, Screenplay (1979; revised 2005)",
            beats = listOf(
                BeatSeed(
                    "Setup",
                    "Show the protagonist's ordinary world, what they want, and the weakness or problem that will be tested."
                ),
                BeatSeed(
                    "Inciting Incident",
                    "An event breaks the ordinary world and starts the story problem."
                ),
                BeatSeed(
                    "Plot Point 1",
                    "The protagonist commits to acting or crosses into the new situation; the old life is no longer easy to return to. (End of Act I, about one quarter in.)"
                ),
                BeatSeed(
                    "Rising Action",
                    "The protagonist pursues the goal and meets obstacles that grow harder."
                ),
                BeatSeed(
                    "Midpoint",
                    "A reversal, a reveal, or a false victory turns the story and raises the stakes."
                ),
                BeatSeed(
                    "Plot Point 2",
                    "A low point forces the protagonist to face what they have avoided and choose what to do. (End of Act II, about three quarters in.)"
                ),
                BeatSeed(
                    "Climax",
                    "The protagonist faces the main conflict directly; the outcome turns on what they have learned or become."
                ),
                BeatSeed(
                    "Resolution",
                    "Show the new normal and answer the story's main question."
                )
            )
        ),
        BeatSheetTemplate(
            id = "four_act",
            key = "Four-Act",
            displayName = "Four-Part (Four-Act)",
            summary = "Four parts (Setup, Response, Attack, Resolution) joined by two plot points, a midpoint, and an inciting incident.",
            source = "Larry Brooks, Story Engineering (2011) — four-part story structure",
            beats = listOf(
                BeatSeed(
                    "Setup (Part 1)",
                    "Introduce the protagonist, their ordinary world, and what is missing or wrong. (First quarter.)"
                ),
                BeatSeed(
                    "Inciting Incident",
                    "A disturbing event upsets the ordinary world and creates the problem the story will follow. (About one fifth in.)"
                ),
                BeatSeed(
                    "First Plot Point",
                    "The protagonist crosses into the new situation or commits to the problem; there is no easy way back. (About one quarter in.)"
                ),
                BeatSeed(
                    "Response (Part 2)",
                    "The protagonist reacts, learns the new rules, and struggles with the problem while avoiding the real confrontation. (Second quarter.)"
                ),
                BeatSeed(
                    "Midpoint",
                    "A major reveal or attack raises the stakes and makes the problem personal; the protagonist moves from reacting to acting. (Halfway.)"
                ),
                BeatSeed(
                    "Attack (Part 3)",
                    "The protagonist takes the fight to the opposition and meets growing pressure. (Third quarter.)"
                ),
                BeatSeed(
                    "Second Plot Point",
                    "A final piece of information or a defeat changes the plan and launches the last push. (About three quarters in.)"
                ),
                BeatSeed(
                    "Resolution (Part 4)",
                    "The protagonist settles the conflict and the story ends in a new normal. (Last quarter.)"
                )
            )
        ),
        BeatSheetTemplate(
            id = "seven_point",
            key = "Seven-Point",
            displayName = "Seven-Point",
            summary = "Seven turning points from hook to resolution, built around the change from reaction to action.",
            source = "Dan Wells, 7-Point Story Structure (writing lectures; Writing Excuses podcast)",
            beats = listOf(
                BeatSeed(
                    "Hook",
                    "Show the protagonist at the start, in a state that is the opposite of where they will end up."
                ),
                BeatSeed(
                    "Plot Turn 1",
                    "The call to adventure: something changes the protagonist's situation and starts the conflict."
                ),
                BeatSeed(
                    "Pinch Point 1",
                    "Bring in the opposition and apply pressure; the protagonist sees how hard this will be."
                ),
                BeatSeed(
                    "Midpoint",
                    "The protagonist stops reacting and starts acting; they take on the opposition directly."
                ),
                BeatSeed(
                    "Pinch Point 2",
                    "Pressure rises again and the protagonist loses something they relied on."
                ),
                BeatSeed(
                    "Plot Turn 2",
                    "The last piece falls into place and the protagonist knows what they must do."
                ),
                BeatSeed(
                    "Resolution",
                    "The protagonist wins or loses in a way that shows how they have changed."
                )
            )
        ),
        BeatSheetTemplate(
            id = "save_the_cat",
            key = "Save the Cat",
            displayName = "Save the Cat",
            summary = "The 15-beat Blake Snyder Beat Sheet, from opening image to final image.",
            source = "Blake Snyder, Save the Cat! (2005) — the Blake Snyder Beat Sheet",
            beats = listOf(
                BeatSeed("Opening Image", "Show the world and the protagonist before the story changes them."),
                BeatSeed(
                    "Theme Stated",
                    "Someone says, often to the protagonist, what the story is really about; the protagonist does not get it yet."
                ),
                BeatSeed(
                    "Setup",
                    "Introduce the protagonist's ordinary life, goals, and the people around them."
                ),
                BeatSeed("Catalyst", "An outside event shakes the ordinary world and starts the story."),
                BeatSeed(
                    "Debate",
                    "The protagonist hesitates and weighs whether to change or act."
                ),
                BeatSeed(
                    "Break into Two",
                    "The protagonist chooses to step into the new world or new situation."
                ),
                BeatSeed(
                    "B Story",
                    "Introduce a second thread, often a relationship, that carries the story's theme."
                ),
                BeatSeed(
                    "Fun and Games",
                    "Explore the premise: the promise of the story's poster, where the protagonist tests the new world."
                ),
                BeatSeed(
                    "Midpoint",
                    "A false victory or false defeat raises the stakes and makes the goal clearer."
                ),
                BeatSeed(
                    "Bad Guys Close In",
                    "Opposition gathers and pressure builds; the protagonist's team or plan cracks."
                ),
                BeatSeed(
                    "All Is Lost",
                    "The lowest point: the protagonist loses what mattered most."
                ),
                BeatSeed(
                    "Dark Night of the Soul",
                    "The protagonist sits with the loss and finally sees what they must change."
                ),
                BeatSeed(
                    "Break into Three",
                    "A new idea or resolve from the B Story gives the protagonist a way forward."
                ),
                BeatSeed(
                    "Finale",
                    "The protagonist uses what they learned to take on the opposition step by step."
                ),
                BeatSeed(
                    "Final Image",
                    "Show the changed world and protagonist, the opposite of the opening image."
                )
            )
        ),
        BeatSheetTemplate(
            id = "heros_journey",
            key = "Hero's Journey",
            displayName = "Hero's Journey",
            summary = "The 12 stages of the mythic journey, from the ordinary world to the return with the elixir.",
            source = "Christopher Vogler, The Writer's Journey (1992; 3rd ed. 2007), after Joseph Campbell (1949)",
            beats = listOf(
                BeatSeed(
                    "Ordinary World",
                    "Show the hero's normal life, what they want, and what is missing."
                ),
                BeatSeed(
                    "Call to Adventure",
                    "Something invites or forces the hero out of the ordinary world."
                ),
                BeatSeed(
                    "Refusal of the Call",
                    "The hero hesitates or refuses because of fear or duty."
                ),
                BeatSeed(
                    "Meeting the Mentor",
                    "The hero gets guidance, a gift, or a push from someone who has been there."
                ),
                BeatSeed(
                    "Crossing the First Threshold",
                    "The hero commits and steps into the special world; there is no easy return."
                ),
                BeatSeed(
                    "Tests, Allies, and Enemies",
                    "The hero learns the rules of the new world, finds allies, and meets enemies."
                ),
                BeatSeed(
                    "Approach to the Inmost Cave",
                    "The hero prepares for the central challenge and the danger grows."
                ),
                BeatSeed(
                    "Ordeal",
                    "The hero faces a direct test of life or death; the story's central trial."
                ),
                BeatSeed(
                    "Reward",
                    "The hero survives and takes the prize, knowledge, or object."
                ),
                BeatSeed(
                    "The Road Back",
                    "The hero starts the journey home, pursued or pressured by the consequences."
                ),
                BeatSeed(
                    "Resurrection",
                    "A final test puts everything on the line; the hero must prove they have changed."
                ),
                BeatSeed(
                    "Return with the Elixir",
                    "The hero comes home with something that changes the ordinary world."
                )
            )
        ),
        BeatSheetTemplate(
            id = "romance",
            key = "Romance Beat Sheet",
            displayName = "Romance Beat Sheet",
            summary = "Four phases (Setup, Falling in Love, Retreating, Happily Ever After) with the key romance beats.",
            source = "Gwen Hayes, Romancing the Beat (2016)",
            beats = listOf(
                BeatSeed(
                    "Setup: Ordinary World",
                    "Show the protagonist's life before love, and the wound or fear that blocks it."
                ),
                BeatSeed(
                    "Setup: Meet Cute / No Way",
                    "Bring the love interests together in a way that shows attraction and the reason it cannot work."
                ),
                BeatSeed(
                    "Falling in Love: Fun and Games",
                    "The characters grow closer and the reader enjoys the falling-in-love phase."
                ),
                BeatSeed(
                    "Falling in Love: Midpoint",
                    "A turning point makes the bond deeper and raises the stakes of the romance."
                ),
                BeatSeed(
                    "Retreating: Bad Guys Close In",
                    "Fears, secrets, or outside pressure push the couple apart."
                ),
                BeatSeed(
                    "Retreating: Dark Night",
                    "The breakup or lowest point: the relationship seems lost."
                ),
                BeatSeed(
                    "Happily Ever After: Grand Gesture",
                    "One or both characters act selflessly to show they have changed and choose love."
                ),
                BeatSeed(
                    "Happily Ever After: Final Image",
                    "Show the couple together and the love that changed them."
                )
            )
        ),
        BeatSheetTemplate(
            id = "mystery_thriller",
            key = "Mystery / Thriller",
            displayName = "Mystery / Thriller",
            summary = "Crime, sleuth, clues, a midpoint turn, pressure, and a reveal that pays off the clues.",
            source = "Hallie Ephron, Writing and Selling Your Mystery Novel (2005; revised 2017)",
            beats = listOf(
                BeatSeed(
                    "The Crime or Disruption",
                    "Show the crime, threat, or shocking event that starts the mystery."
                ),
                BeatSeed(
                    "The Sleuth Is Drawn In",
                    "Introduce the investigator and why they take the case or cannot let it go."
                ),
                BeatSeed(
                    "First Clues and Suspects",
                    "Lay out the first facts, suspects, and questions for the reader."
                ),
                BeatSeed(
                    "Lines of Inquiry",
                    "The sleuth investigates, follows leads, and faces obstacles or red herrings."
                ),
                BeatSeed(
                    "Midpoint Reveal",
                    "A new clue or twist changes what the sleuth thought they knew and raises the danger."
                ),
                BeatSeed(
                    "Pressure and Setback",
                    "The opposition strikes; the sleuth is wrong, trapped, or loses something important."
                ),
                BeatSeed(
                    "The Reveal",
                    "The sleuth puts the pieces together and confronts the truth in a scene that pays off the clues."
                ),
                BeatSeed(
                    "Aftermath",
                    "Show the cost, what justice or resolution looks like, and how the sleuth has changed."
                )
            )
        ),
        BeatSheetTemplate(
            id = "slice_of_life",
            key = "Slice of Life",
            displayName = "Slice of Life",
            summary = "A gentle open template for small, character-led stories. No single published beat sheet is claimed.",
            source = "Open template: plain prompts for small, character-led stories",
            beats = listOf(
                BeatSeed(
                    "Ordinary Rhythm",
                    "Show an everyday life, place, and routine that feel real and specific."
                ),
                BeatSeed(
                    "Small Disruption",
                    "A small change or a new person enters the routine."
                ),
                BeatSeed(
                    "Deepening Days",
                    "Show the routine shifting through a few scenes that reveal the characters."
                ),
                BeatSeed(
                    "Quiet Turn",
                    "A small but meaningful moment changes how the character sees their life."
                ),
                BeatSeed(
                    "New Normal",
                    "Return to the rhythm with a small change that marks what happened."
                )
            )
        ),
        BeatSheetTemplate(
            id = "freeform",
            key = "Freeform",
            displayName = "Freeform",
            summary = "Start with no beats and add your own.",
            source = "Open template: add your own beats",
            beats = emptyList()
        )
    )

    fun byKey(key: String): BeatSheetTemplate? =
        all.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }

    fun beatsFor(key: String): List<BeatSeed> = byKey(key)?.beats.orEmpty()
}

/** Pure beat-sheet operations shared by the app and the unit tests. */
object BeatSheetOps {

    /** Moves a beat by [delta] places and renumbers positions from 0. */
    fun move(beats: List<Beat>, beatId: Long, delta: Int): List<Beat> {
        val ordered = beats.sortedWith(compareBy({ it.position }, { it.id })).toMutableList()
        val index = ordered.indexOfFirst { it.id == beatId }
        if (index < 0) return ordered
        val target = (index + delta).coerceIn(0, ordered.lastIndex)
        if (target != index) {
            val moved = ordered.removeAt(index)
            ordered.add(target, moved)
        }
        return ordered.mapIndexed { position, beat ->
            if (beat.position == position) beat else beat.copy(position = position)
        }
    }

    /** All beats mapped to [chapterNumber], in beat-sheet order. */
    fun mappedToChapter(beats: List<Beat>, chapterNumber: Int): List<Beat> =
        beats.filter { it.chapterNumber == chapterNumber }.sortedWith(compareBy({ it.position }, { it.id }))

    /** The first active (not skipped) beat mapped to [chapterNumber], if any. */
    fun activeMappedToChapter(beats: List<Beat>, chapterNumber: Int): Beat? =
        beats.filter { !it.isSkipped && it.chapterNumber == chapterNumber && it.purpose.isNotBlank() }
            .minWithOrNull(compareBy({ it.position }, { it.id }))
}
