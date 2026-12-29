package com.example.textanimation.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.example.textanimation.scene.Animation
import com.example.textanimation.settings.ClipSize
import com.example.textanimation.spec.Act
import com.example.textanimation.spec.AnimationSpec
import com.example.textanimation.spec.Figure
import com.example.textanimation.spec.StickMove
import com.example.textanimation.spec.TextStyle
import com.example.textanimation.spec.id

/**
 * One character playing [animation], drawn in the theme's text color with no background of its own. With
 * [stickMan] the stick-man plays it in the character's place.
 */
@Composable
fun CharacterPreview(character: Char, animation: Animation, stickMan: Boolean = false) {
    val ink = "#%06X".format(MaterialTheme.colorScheme.onSurface.toArgb() and 0xFFFFFF)
    // Low enough that jumps stay in view.
    val spec = remember(character, animation, stickMan, ink) {
        val style = TextStyle(sizeFraction = 0.2, color = ink, positionY = 0.6)
        val plain = AnimationSpec(character.toString(), listOf(Act(0, animation.id)), 3000, style)
        if (!stickMan) plain
        else plain.copy(acts = emptyList(), figures = listOf(Figure(0, StickMove.WAVE.id, animation.id)))
    }
    Preview(spec, ClipSize.SQUARE, Modifier.fillMaxWidth(), background = false)
}

/** The whole library played by [character]. [current] is outlined; [onPick] makes the tiles tappable. */
@Composable
fun AnimationTiles(
    character: Char,
    current: String?,
    onPick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    stickMan: Boolean = false,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.heightIn(max = 360.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(Animation.entries, key = { it.id }) { animation ->
            val tap = if (onPick == null) Modifier else Modifier.clickable { onPick(animation.id) }
            val outline = if (animation.id == current) MaterialTheme.colorScheme.primary else Color.Transparent
            Column(tap.border(3.dp, outline).padding(3.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                CharacterPreview(character, animation, stickMan)
                Text(animation.title, style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}
