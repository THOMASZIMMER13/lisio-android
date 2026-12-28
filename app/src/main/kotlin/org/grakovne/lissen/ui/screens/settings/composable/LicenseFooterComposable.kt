package org.grakovne.lissen.ui.screens.settings.composable

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.grakovne.lissen.BuildConfig
import org.grakovne.lissen.R

@Composable
fun LicenseFooterComposable() {
  Column(
    modifier =
      Modifier
        .testTag("settingsFooter")
        .fillMaxWidth()
        .padding(16.dp),
  ) {
    HorizontalDivider(
      modifier = Modifier.padding(horizontal = 12.dp),
      color = colorScheme.onSurface.copy(alpha = 0.2f),
    )

    Text(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(top = 16.dp)
          .align(Alignment.CenterHorizontally),
      text = "Lisio ${BuildConfig.VERSION_NAME}",
      style =
        TextStyle(
          fontFamily = FontFamily.Monospace,
          textAlign = TextAlign.Center,
        ),
    )
    // the credit to the original project and the licence both apps are under
    Text(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(top = 8.dp),
      text = stringResource(R.string.about_credit),
      style = typography.bodyMedium.copy(textAlign = TextAlign.Center),
    )
    Text(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(top = 4.dp),
      text = stringResource(R.string.about_licence),
      style = typography.bodyMedium.copy(textAlign = TextAlign.Center),
      color = colorScheme.onSurfaceVariant,
    )
  }
}
