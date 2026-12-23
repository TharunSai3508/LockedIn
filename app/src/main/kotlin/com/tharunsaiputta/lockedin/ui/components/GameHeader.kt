package com.tharunsaiputta.lockedin.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.tharunsaiputta.lockedin.R
import com.tharunsaiputta.lockedin.core.game.GameSetup
import com.tharunsaiputta.lockedin.core.game.GameStatus
import com.tharunsaiputta.lockedin.core.game.GameTimer
import com.tharunsaiputta.lockedin.game.escape.venue.ClassicLab
import com.tharunsaiputta.lockedin.game.escape.venue.Venues
import com.tharunsaiputta.lockedin.ui.theme.Palette
import com.tharunsaiputta.lockedin.ui.theme.Type
import java.util.Locale
import kotlinx.coroutines.delay

/** Room, venue, seed, time and score. */
@Composable
fun GameHeader(status: GameStatus, onBack: () -> Unit, title: String = status.board.roomName) {
    TopRow(
        title = title,
        subtitle = stringResource(
            R.string.game_subtitle,
            status.venue,
            status.setup.seedText(),
            status.board.roomNumber,
            status.board.roomCount,
        ),
        onBack = onBack,
    ) {
        Column(horizontalAlignment = Alignment.End) {
            Text(formatTime(elapsedMillis(status.timer)), style = Type.Timer, color = Palette.Text)
            Text(
                pluralStringResource(R.plurals.points_short, status.score, status.score),
                style = Type.CodeSmall,
                color = status.setup.accent(),
            )
        }
    }
}

/** The playing time, kept up to date while the timer runs. */
@Composable
private fun elapsedMillis(timer: GameTimer): Long {
    var now by remember(timer) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(timer) {
        while (!timer.isPaused && timer.stoppedAtMillis == null) {
            now = System.currentTimeMillis()
            delay(MILLIS_PER_SECOND - timer.elapsedAt(now) % MILLIS_PER_SECOND)
        }
    }
    return timer.elapsedAt(now)
}

/** For example 04:37, or 1:04:37 after an hour. */
fun formatTime(millis: Long): String {
    val seconds = millis / MILLIS_PER_SECOND
    val hours = seconds / 3600
    val rest = String.format(Locale.ROOT, "%02d:%02d", seconds / 60 % 60, seconds % 60)
    return if (hours > 0) "$hours:$rest" else rest
}

@Composable
fun GameSetup.seedText(): String = when (this) {
    is GameSetup.EscapeRoom -> seed.toString()
    GameSetup.ClassicLab -> stringResource(R.string.classic_seed)
}

fun GameSetup.venueName(): String = when (this) {
    // A record can be older than the venues of this version.
    is GameSetup.EscapeRoom -> if (venueId in Venues.ids) Venues.get(venueId).name else venueId
    GameSetup.ClassicLab -> ClassicLab.game.venue
}

fun GameSetup.accent(): Color = when (this) {
    is GameSetup.EscapeRoom -> venueAccent(venueId)
    GameSetup.ClassicLab -> Palette.Lab
}

fun venueAccent(venueId: String): Color = when (venueId) {
    "manor" -> Palette.Manor
    "spaceship" -> Palette.Spaceship
    else -> Palette.Lab
}

private const val MILLIS_PER_SECOND = 1_000L
