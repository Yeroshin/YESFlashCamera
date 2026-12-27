package com.yes.shared.domain

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

abstract class UseCase<REQUEST, RESULT>(
    protected val dispatcher: CoroutineDispatcher
) {

    // Standard suspend calls
    suspend operator fun invoke(params: REQUEST): RESULT {
        return withContext(dispatcher) {
            run(params)
        }
    }

    suspend operator fun invoke(): RESULT {
        return withContext(dispatcher) {
            run()
        }
    }

    // Methods to be overridden by subclasses
    open suspend fun run(params: REQUEST): RESULT {
        throw NotImplementedError("Implementation for parameters required")
    }

    open suspend fun run(): RESULT {
        throw NotImplementedError("Implementation for no-parameters required")
    }
}
