package org.grakovne.lissen.ui.screens.settings.about

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.grakovne.lissen.R
import org.grakovne.lissen.ui.screens.settings.composable.AppUpdateComposable
import org.grakovne.lissen.ui.screens.settings.composable.GitHubLinkComposable
import org.grakovne.lissen.ui.screens.settings.composable.LicenseFooterComposable
import org.grakovne.lissen.ui.screens.settings.composable.SettingsSectionHeaderComposable

/**
 * "About", at the end of the settings: the parts that were already there (the installed version
 * and the update, the code, the licence and the credit to Lissen), under one heading TalkBack
 * can jump to, then the author's other apps. Kept in its own file, so that the settings screen
 * of Lissen changes by one call only.
 */
@Composable
fun AboutSectionComposable() {
  SettingsSectionHeaderComposable(title = stringResource(R.string.about_title))

  AppUpdateComposable()

  GitHubLinkComposable()

  LicenseFooterComposable()

  OtherAppsComposable()
}
