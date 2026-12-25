package com.muttaqien.glossaquran

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.*

private const val OfflineJobId = 604

internal class OfflineScheduler(private val context: Context) {
    private val scheduler = context.getSystemService(JobScheduler::class.java)

    fun enqueue(replace: Boolean): Boolean = try {
        val builder = JobInfo.Builder(OfflineJobId, ComponentName(context, OfflineJob::class.java))
            .setPersisted(true)
            .setBackoffCriteria(30_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
        if (Build.VERSION.SDK_INT >= 28) {
            builder.setRequiredNetwork(NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build())
        } else {
            // Android 8 lacks a transport constraint. The socket gate is mandatory on all APIs.
            builder.setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        }
        scheduler != null && ((!replace && scheduler.getPendingJob(OfflineJobId) != null) ||
            scheduler.schedule(builder.build()) == JobScheduler.RESULT_SUCCESS)
    } catch (_: RuntimeException) {
        false
    }

    fun cancel() { scheduler?.cancel(OfflineJobId) }
}

internal fun ConnectivityManager?.openWifi(url: String, assigned: Network? = null): HttpURLConnection {
    try {
        val network = this?.activeNetwork ?: throw DownloadWifiRequired()
        if ((assigned != null && network != assigned) || getNetworkCapabilities(network)?.canDownload() != true) {
            throw DownloadWifiRequired()
        }
        return network.openConnection(URL(url)) as HttpURLConnection
    } catch (_: SecurityException) {
        throw DownloadWifiRequired()
    }
}

// JobScheduler owns the work independently of the Activity. No foreground
// overlay or notification is needed. A stopped job leaves its partial ZIP intact.
class OfflineJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val downloads = MushafDownloads.get(application)
        running = scope.launch {
            yield()
            val network = if (Build.VERSION.SDK_INT >= 28) params.network else null
            val retry = try {
                if (Build.VERSION.SDK_INT >= 28 && network == null) true
                else downloads.runPending(network)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                true
            }
            ensureActive()
            jobFinished(params, retry && downloads.requested)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return MushafDownloads.get(application).requested
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
