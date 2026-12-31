package org.openstrap.core.settings

import platform.Foundation.NSLocale
import platform.Foundation.countryCode
import platform.Foundation.currentLocale

internal actual fun phoneRegion(): String = NSLocale.currentLocale.countryCode.orEmpty()
