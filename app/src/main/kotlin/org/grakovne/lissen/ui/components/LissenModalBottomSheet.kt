package org.grakovne.lissen.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LissenModalBottomSheet(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  containerColor: Color = colorScheme.background,
  scrollable: Boolean = true,
  content: @Composable ColumnScope.() -> Unit,
) {
  ModalBottomSheet(
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    containerColor = containerColor,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    dragHandle = { AccessibleDragHandle() },
  ) {
    when (scrollable) {
      true -> {
        Column(
          modifier =
            Modifier
              .testTag("bottomSheetContent")
              .fillMaxWidth()
              .verticalScroll(rememberScrollState()),
          content = content,
        )
      }

      false -> {
        Column(
          modifier = Modifier.testTag("bottomSheetContent"),
          content = content,
        )
      }
    }
  }
}

/**
 * Material's sheet handle is 32 dp wide, under the 48 dp TalkBack and Android ask of a touch
 * target: the same handle, centred in a 48 dp area. Its expand and close actions are unchanged.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccessibleDragHandle() {
  Box(
    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
    contentAlignment = Alignment.Center,
  ) {
    BottomSheetDefaults.DragHandle()
  }
}
