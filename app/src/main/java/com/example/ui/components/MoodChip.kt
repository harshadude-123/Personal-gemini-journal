package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Terrain
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MoodChallenged
import com.example.ui.theme.MoodCurious
import com.example.ui.theme.MoodEnergized
import com.example.ui.theme.MoodGrateful
import com.example.ui.theme.MoodPeaceful
import com.example.ui.theme.MoodReflective

enum class JournalMood(val label: String, val color: Color, val icon: ImageVector) {
    PEACEFUL("Peaceful", MoodPeaceful, Icons.Default.SelfImprovement),
    GRATEFUL("Grateful", MoodGrateful, Icons.Default.Favorite),
    REFLECTIVE("Reflective", MoodReflective, Icons.Default.AutoAwesome),
    ENERGIZED("Energized", MoodEnergized, Icons.Default.Bolt),
    CHALLENGED("Challenged", MoodChallenged, Icons.Default.Terrain),
    CURIOUS("Curious", MoodCurious, Icons.Default.Psychology);

    companion object {
        fun fromLabel(label: String): JournalMood {
            return values().firstOrNull { it.label.equals(label, ignoreCase = true) } ?: REFLECTIVE
        }
    }
}

@Composable
fun MoodChip(
    mood: JournalMood,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backgroundColor = if (isSelected) {
        mood.color.copy(alpha = 0.18f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    }

    val borderColor = if (isSelected) mood.color else Color.Transparent

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .testTag("mood_chip_${mood.label.lowercase()}")
            .clip(RoundedCornerShape(20.dp))
            .background(backgroundColor)
            .border(1.2.dp, borderColor, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .height(28.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(mood.color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Icon(
            imageVector = mood.icon,
            contentDescription = mood.label,
            tint = if (isSelected) mood.color else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = mood.label,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
            color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
