package com.zadalmuslim.app.alarm

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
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
        // Before anything goes on, which would ask for this job once more.
        running = params.extras.getInt(NETWORK)
        val riwayat = listOf(false, true).map { MushafPages.get(this, it) }
        val work = riwayat.mapNotNull { it.goOn() }
        if (work.isEmpty()) {
            running = null
            return false
        }
        waiting = CoroutineScope(Dispatchers.Main).launch {
            work.joinAll()
            running = null
            jobFinished(params, riwayat.any { it.shelf.value.wanted.isNotEmpty() })
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        waiting?.cancel()
        running = null
        return true
    }

    companion object {
        private const val ID = 8
        private const val NETWORK = "network"

        /** The kind of network of the job that runs now. */
        @Volatile
        private var running: Int? = null

        /**
         * A job that waits is replaced, because after some failures it can wait for hours. [mayCost]: also
         * with the data of the phone, though not abroad.
         */
        fun schedule(context: Context, mayCost: Boolean) {
            val network = when {
                !mayCost -> JobInfo.NETWORK_TYPE_UNMETERED
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> JobInfo.NETWORK_TYPE_NOT_ROAMING
                else -> JobInfo.NETWORK_TYPE_ANY
            }
            if (running == network) return
            val jobs = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            jobs.schedule(
                JobInfo.Builder(ID, ComponentName(context, MushafJob::class.java))
                    .setRequiredNetworkType(network)
                    .setExtras(PersistableBundle().apply { putInt(NETWORK, network) })
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
