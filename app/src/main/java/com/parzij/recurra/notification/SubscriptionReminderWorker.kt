package com.parzij.recurra.notification

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.parzij.recurra.RecurraApplication
import java.io.IOException

class SubscriptionReminderWorker internal constructor(
    context: Context,
    parameters: WorkerParameters,
    private val injectedCheck: ReminderCheck?,
) : CoroutineWorker(context, parameters) {
    constructor(context: Context, parameters: WorkerParameters) : this(context, parameters, null)

    override suspend fun doWork(): Result {
        val check = injectedCheck ?: (applicationContext as RecurraApplication).container.reminders?.check
            ?: return Result.success()
        val retry = try {
            check.run()
        } catch (_: IOException) {
            true
        }
        return if (retry && runAttemptCount < 2) Result.retry() else Result.success()
    }
}
