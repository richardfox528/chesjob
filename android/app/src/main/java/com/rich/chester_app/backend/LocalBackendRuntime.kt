package com.rich.chester_app.backend

import android.content.Context

/**
 * Process-wide runtime for the embedded Kotlin backend. The configuration is
 * read from encrypted device storage and can be updated without restarting.
 */
class LocalBackendRuntime private constructor(context: Context) {
    private val appContext = context.applicationContext
    val configStore = SecureBackendConfigStore(appContext)
    val engine: LocalBackendEngine by lazy {
        LocalBackendEngine(appContext, configStore.load())
    }

    fun saveConfiguration(environment: BackendEnvironment) {
        configStore.save(environment)
        engine.reconfigure(environment)
    }

    companion object {
        @Volatile
        private var instance: LocalBackendRuntime? = null
        private val lock = Any()

        fun get(context: Context): LocalBackendRuntime {
            instance?.let { return it }
            synchronized(lock) {
                instance?.let { return it }
                return LocalBackendRuntime(context.applicationContext).also { instance = it }
            }
        }
    }
}
