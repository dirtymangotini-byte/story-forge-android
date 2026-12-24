package com.mangotini.storyforge

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.mangotini.storyforge.ui.StoryForgeRoot
import com.mangotini.storyforge.ui.theme.StoryForgeTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as StoryForgeApp).container
        setContent {
            StoryForgeTheme {
                StoryForgeRoot(container)
            }
        }
    }
}
