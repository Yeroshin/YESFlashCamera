package com.yes.shared.domain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException

interface CoroutinesUseCaseRunner {
    val useCaseCoroutineScope: CoroutineScope

    fun withUseCaseScope(
        loadingUpdater: ((Boolean) -> Unit)? = null,
        onError: ((Throwable) -> Unit)? = null,
        onComplete: (() -> Unit)? = null,
        block: (suspend () -> Unit)
    ): Job {
        return useCaseCoroutineScope.launch {
            loadingUpdater?.invoke(true)
            try {
                block()
            }  catch (e: CancellationException) {
                // Обязательно пробрасываем отмену дальше!
                throw e
            } catch (e: Exception) {
                onError?.invoke(e)
            } finally {
                loadingUpdater?.invoke(false)
                onComplete?.invoke()
            }
        }
    }
}
