package org.grakovne.lissen.ui.screens.player.composable

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.grakovne.lissen.R
import org.grakovne.lissen.common.withHaptic
import org.grakovne.lissen.domain.ChaptersTimerOption
import org.grakovne.lissen.domain.DurationTimerOption
import org.grakovne.lissen.domain.LibraryType
import org.grakovne.lissen.domain.TimerOption
import org.grakovne.lissen.ui.components.LissenModalBottomSheet
import org.grakovne.lissen.ui.components.slider.SleepTimerSlider
import org.grakovne.lissen.ui.components.timerOptionText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimerComposable(
  currentOption: TimerOption?,
  libraryType: LibraryType,
  onOptionSelected: (TimerOption?) -> Unit,
  onDismissRequest: () -> Unit,
) {
  val context = LocalContext.current

  LissenModalBottomSheet(
    containerColor = colorScheme.background,
    onDismissRequest = onDismissRequest,
    content = {
      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .padding(bottom = 16.dp)
            .padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        Text(
          text = stringResource(R.string.timer_title),
          style = typography.bodyLarge,
        )

        SleepTimerSlider(
          libraryType = libraryType,
          context = context,
          option = currentOption,
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(vertical = 16.dp),
          onUpdate = {
            onOptionSelected(it)
          },
        )

        TimerPresets(
          title = stringResource(R.string.timer_presets_minutes),
          presets = DurationPresets,
          currentOption = currentOption,
          libraryType = libraryType,
          onOptionSelected = onOptionSelected,
        )

        TimerPresets(
          title =
            when (libraryType) {
              LibraryType.LIBRARY -> stringResource(R.string.timer_presets_chapters)
              else -> stringResource(R.string.timer_presets_episodes)
            },
          presets = ChaptersPresets,
          currentOption = currentOption,
          libraryType = libraryType,
          onOptionSelected = onOptionSelected,
        )
      }
    },
  )
}

/** A row of round buttons, each spoken in full ("30 minutes", "After 3 chapters"). */
@Composable
private fun TimerPresets(
  title: String,
  presets: List<TimerOption?>,
  currentOption: TimerOption?,
  libraryType: LibraryType,
  onOptionSelected: (TimerOption?) -> Unit,
) {
  val view = LocalView.current
  val context = LocalContext.current

  Text(
    text = title,
    style = typography.labelMedium,
    color = colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
  )

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceEvenly,
  ) {
    presets.forEach { value ->
      val isSelected = currentOption.isSame(value)
      val optionDescription =
        when (value) {
          null -> stringResource(R.string.a11y_timer_off)
          else -> value.timerOptionText(context, libraryType)
        }

      FilledTonalButton(
        onClick = {
          withHaptic(view) {
            onOptionSelected(value)
          }
        },
        modifier =
          Modifier
            .size(56.dp)
            .semantics(mergeDescendants = true) {
              contentDescription = optionDescription
              selected = isSelected
            },
        shape = CircleShape,
        colors =
          ButtonDefaults.filledTonalButtonColors(
            containerColor = if (isSelected) colorScheme.primary else colorScheme.surfaceContainer,
            contentColor = if (isSelected) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
          ),
        contentPadding = PaddingValues(0.dp),
      ) {
        when (value) {
          null -> {
            val iconSize = with(LocalDensity.current) { typography.labelMedium.fontSize.toDp() } * 1.5f

            Icon(
              imageVector = Icons.Outlined.Close,
              contentDescription = null,
              modifier = Modifier.size(iconSize),
            )
          }

          else -> {
            Text(
              text =
                when (value) {
                  is DurationTimerOption -> value.duration.toString()
                  is ChaptersTimerOption -> value.chapters.toString()
                },
              style =
                when (isSelected) {
                  true -> typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                  false -> typography.labelMedium
                },
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }
  }
}

private fun TimerOption?.isSame(that: TimerOption?) =
  when (this) {
    is ChaptersTimerOption -> that == this
    is DurationTimerOption -> that is DurationTimerOption && that.duration == this.duration
    null -> that == null
  }

private val DurationPresets =
  listOf(
    null,
    DurationTimerOption(10),
    DurationTimerOption(15),
    DurationTimerOption(30),
    DurationTimerOption(60),
  )

private val ChaptersPresets = listOf(1, 2, 3, 5).map { ChaptersTimerOption(it) }
