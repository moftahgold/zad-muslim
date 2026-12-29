package com.zadalmuslim.app.alarm

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.UserManager
import com.zadalmuslim.core.MINUTE_MS

/**
 * Arms the alarms again every few hours. Some phones drop the alarms of apps they put to sleep, and
 * this brings them back even if the app is not opened for days.
 */
class WatchdogJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Alarms.armAll(this)
        if (Alarms.heldAgain(this)) Notices.held(this)
        return false
    }

    override fun onStopJob(params: JobParameters): Boolean = false

    companion object {
        private const val ID = 7

        fun schedule(context: Context) {
            // Jobs belong to storage that opens with the first unlock. Until then the alarms are enough.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val user = context.getSystemService(Context.USER_SERVICE) as UserManager
                if (!user.isUserUnlocked) return
            }
            val jobs = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (jobs.allPendingJobs.any { it.id == ID }) return
            jobs.schedule(
                JobInfo.Builder(ID, ComponentName(context, WatchdogJob::class.java))
                    .setPeriodic(6 * 60 * MINUTE_MS)
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
