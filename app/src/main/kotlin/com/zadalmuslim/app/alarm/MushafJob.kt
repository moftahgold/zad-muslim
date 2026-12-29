package com.zadalmuslim.app.alarm

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.zadalmuslim.app.data.MushafPages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/** Lets the phone go on fetching the mushaf after the app is closed, and again when the connection is back. */
class MushafJob : JobService() {
    private var waiting: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val riwayat = listOf(false, true).map { MushafPages.get(this, it) }
        val work = riwayat.mapNotNull { it.goOn() }
        if (work.isEmpty()) return false
        waiting = CoroutineScope(Dispatchers.Main).launch {
            work.joinAll()
            jobFinished(params, riwayat.any { it.shelf.value.wanted.isNotEmpty() })
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        waiting?.cancel()
        return true
    }

    companion object {
        private const val ID = 8

        fun schedule(context: Context) {
            val jobs = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            if (jobs.allPendingJobs.any { it.id == ID }) return
            jobs.schedule(
                JobInfo.Builder(ID, ComponentName(context, MushafJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
