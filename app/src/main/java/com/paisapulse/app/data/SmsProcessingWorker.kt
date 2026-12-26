package com.paisapulse.app.data

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.paisapulse.app.data.repository.TransactionRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WorkerEntryPoint {
    fun repository(): TransactionRepository
}

class Worker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val repository by lazy {
        EntryPointAccessors.fromApplication(
            applicationContext,
            WorkerEntryPoint::class.java
        ).repository()
    }

    override suspend fun doWork(): Result {
        val text = inputData.getString(KEY_TEXT)
        val source = inputData.getString(KEY_SOURCE)

        if (text.isNullOrBlank() || source.isNullOrBlank()) {
            Log.e("PaisaPulse", "Worker stopped: missing SMS text or source")
            SmsStatusStore.set(
                applicationContext,
                "SMS processing failed: worker input was missing"
            )
            return Result.failure()
        }

        Log.i(
            "PaisaPulse",
            "Worker started attempt=$runAttemptCount source=$source chars=${text.length}"
        )
        SmsStatusStore.set(applicationContext, "Categorizing transaction SMS")

        return try {
            val saved = repository.processCapturedTransaction(
                rawText = text,
                source = source
            )

            Log.i("PaisaPulse", "Worker finished transactionSaved=$saved")

            if (saved) {
                SmsStatusStore.set(applicationContext, "Transaction saved")
                Result.success()
            } else {
                Log.w("PaisaPulse", "Repository returned false; transaction not saved")
                SmsStatusStore.set(
                    applicationContext,
                    "Transaction wasn’t saved; check Logcat"
                )
                Result.failure()
            }
        } catch (exception: Exception) {
            Log.e(
                "PaisaPulse",
                "Transaction processing failed attempt=$runAttemptCount",
                exception
            )

            SmsStatusStore.set(
                applicationContext,
                "Transaction request failed; check Logcat"
            )

            if (runAttemptCount < 4) {
                Result.retry()
            } else {
                Result.failure()
            }
        }
    }

    companion object {
        const val KEY_TEXT = "transaction_text"
        const val KEY_SOURCE = "transaction_source"
    }
}