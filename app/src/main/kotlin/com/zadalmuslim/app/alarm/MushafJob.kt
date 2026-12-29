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
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/** Lets the phone go on fetching the mushaf after the app is closed, and again when the connection is back. One job for each riwayah. */
class MushafJob : JobService() {
    private val waiting = HashMap<Int, Job>()

    override fun onStartJob(params: JobParameters): Boolean {
        val id = params.jobId
        // Before it goes on, which would ask for this job once more.
        running[id] = params.extras.getInt(NETWORK)
        val pages = MushafPages.get(this, id == QALUN)
        val work = pages.goOn()
        if (work == null) {
            running.remove(id)
            return false
        }
        waiting[id] = CoroutineScope(Dispatchers.Main).launch {
            work.join()
            running.remove(id)
            jobFinished(params, pages.shelf.value.wanted.isNotEmpty())
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        waiting.remove(params.jobId)?.cancel()
        running.remove(params.jobId)
        return true
    }

    companion object {
        private const val HAFS = 8
        private const val QALUN = 9
        private const val NETWORK = "network"

        /** The kind of network of each job that runs now. */
        private val running = ConcurrentHashMap<Int, Int>()

        /**
         * A job that waits is replaced, because after some failures it can wait for hours. [mayCost]: also
         * with the data of the phone, though not abroad.
         */
        fun schedule(context: Context, qalun: Boolean, mayCost: Boolean) {
            val id = if (qalun) QALUN else HAFS
            val network = when {
                !mayCost -> JobInfo.NETWORK_TYPE_UNMETERED
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.N -> JobInfo.NETWORK_TYPE_NOT_ROAMING
                else -> JobInfo.NETWORK_TYPE_ANY
            }
            if (running[id] == network) return
            val jobs = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
            jobs.schedule(
                JobInfo.Builder(id, ComponentName(context, MushafJob::class.java))
                    .setRequiredNetworkType(network)
                    .setExtras(PersistableBundle().apply { putInt(NETWORK, network) })
                    .setPersisted(true)
                    .build(),
            )
        }
    }
}
