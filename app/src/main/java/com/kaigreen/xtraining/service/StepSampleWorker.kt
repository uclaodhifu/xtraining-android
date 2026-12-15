package com.kaigreen.xtraining.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.*
import com.kaigreen.xtraining.data.AppDatabase
import com.kaigreen.xtraining.data.HealthConnectRepo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

/**
 * 每 15 分钟采一次手机计步器（Sensor.TYPE_STEP_COUNTER）样本存入 Room
 */
class StepSampleWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val repo = HealthConnectRepo(applicationContext)
        if (repo.isStepSensorSupported() && repo.isActivityRecognitionGranted()) {
            val dao = AppDatabase.get(applicationContext).dao()
            runCatching { repo.samplePhoneStepsAndStore(dao) }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "xt_phone_step_sampler"

        fun ensureScheduled(context: Context) {
            val req = PeriodicWorkRequestBuilder<StepSampleWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.NONE)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}

/**
 * 开机后采一次计步器基线并重启 15 分钟周期任务（避免开机计数器归零漏算）
 */
class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val repo = HealthConnectRepo(context.applicationContext)
                if (repo.isStepSensorSupported() && repo.isActivityRecognitionGranted()) {
                    val dao = AppDatabase.get(context.applicationContext).dao()
                    runCatching { repo.samplePhoneStepsAndStore(dao) }
                    StepSampleWorker.ensureScheduled(context.applicationContext)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
