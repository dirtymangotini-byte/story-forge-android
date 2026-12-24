package com.mangotini.storyforge.core

import com.mangotini.storyforge.data.ScenePlan

/** One labelled part of the scene-and-sequel template with a plain-English prompt. */
data class SceneSequelPart(val label: String, val prompt: String)

/**
 * The scene-and-sequel template. A scene has a goal, conflict, and setback; the sequel
 * that follows has a reaction, dilemma, and decision. This is paraphrased for Story Forge
 * from Dwight V. Swain, Techniques of the Selling Writer (1965).
 */
object SceneSequelTemplate {

    val parts: List<SceneSequelPart> = listOf(
        SceneSequelPart("Scene goal", "What the point-of-view character wants in this scene."),
        SceneSequelPart("Scene conflict", "What stands in the way and creates pressure."),
        SceneSequelPart("Scene setback", "How the try ends badly: the goal is blocked, made worse, or turned."),
        SceneSequelPart("Sequel reaction", "How the character feels and reacts to the setback."),
        SceneSequelPart("Sequel dilemma", "The choice the character faces: the options and what each costs."),
        SceneSequelPart("Sequel decision", "What the character decides to do next, which starts the next scene.")
    )

    /** The six values of [plan] in template order. */
    fun values(plan: ScenePlan): List<String> = listOf(
        plan.sceneGoal.trim(),
        plan.sceneConflict.trim(),
        plan.sceneSetback.trim(),
        plan.sequelReaction.trim(),
        plan.sequelDilemma.trim(),
        plan.sequelDecision.trim()
    )

    /** True when none of the six template parts has text. */
    fun isEmpty(plan: ScenePlan): Boolean = values(plan).all { it.isEmpty() }

    /** How many of the six template parts have text. */
    fun filledCount(plan: ScenePlan): Int = values(plan).count { it.isNotEmpty() }
}
