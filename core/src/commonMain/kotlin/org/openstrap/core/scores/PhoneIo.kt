package org.openstrap.core.scores

import kotlinx.coroutines.CoroutineDispatcher

/** Where reading and writing the database waits, so it holds up nothing else. */
internal expect val phoneIo: CoroutineDispatcher
