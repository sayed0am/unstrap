package org.openstrap.app.ui.root

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import org.openstrap.app.AppContainer
import org.openstrap.app.ui.alarms.AppBuzzScreen
import org.openstrap.app.ui.alarms.InstalledAppIcons
import org.openstrap.ui.alarms.AppBuzzViewModel

/** Apps that buzz, with the phone's own icons. */
@Composable
internal fun AppBuzzPage(
    container: AppContainer,
    padding: PaddingValues,
    close: () -> Unit,
    vm: AppBuzzViewModel = viewModel(key = "appBuzz", factory = ViewModelFactories.appBuzz(container)),
    icons: InstalledAppIcons = viewModel(key = "appIcons", factory = ViewModelFactories.appIcons(container)),
) = AppBuzzScreen(vm, icons::icon, padding, onBack = close)
