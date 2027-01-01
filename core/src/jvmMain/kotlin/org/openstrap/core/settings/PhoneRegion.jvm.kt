package org.openstrap.core.settings

import java.util.Locale

internal actual fun phoneRegion(): String = Locale.getDefault().country
