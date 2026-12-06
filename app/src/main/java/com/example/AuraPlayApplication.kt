package com.example

import android.app.Application
import android.content.Intent
import android.os.Build
import android.os.Process
import android.util.Log
import kotlin.system.exitProcess

class AuraPlayApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        installGlobalCrashHandler()
    }

    private fun installGlobalCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                val stackTrace = Log.getStackTraceString(throwable)
                Log.e("AuraPlayCrash", "Uncaught exception on thread ${thread.name}", throwable)

                val summary = buildString {
                    appendLine("Thread: ${thread.name}")
                    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE}, API ${Build.VERSION.SDK_INT})")
                    appendLine("Error: ${throwable::class.java.simpleName}: ${throwable.message ?: "No message"}")
                    appendLine()
                    append(stackTrace)
                }

                val intent = Intent(this, CrashActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION
                    )
                    putExtra(CrashActivity.EXTRA_ERROR_TITLE, "${throwable::class.java.simpleName}: ${throwable.message ?: "Unexpected failure"}")
                    putExtra(CrashActivity.EXTRA_STACK_TRACE, summary)
                }
                startActivity(intent)
                Process.killProcess(Process.myPid())
                exitProcess(10)
            } catch (_: Throwable) {
                defaultHandler?.uncaughtException(thread, throwable)
            }
        }
    }
}
