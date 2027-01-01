package org.openstrap.core.scores

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

@Suppress("InjectDispatcher") // This is the one place it is named.
internal actual val phoneIo: CoroutineDispatcher get() = Dispatchers.IO
