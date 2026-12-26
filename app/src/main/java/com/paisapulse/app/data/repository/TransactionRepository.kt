package com.paisapulse.app.data.repository

import android.content.Context
import android.provider.Settings
import android.util.Log
import com.paisapulse.app.data.local.TransactionDao
import com.paisapulse.app.data.local.TransactionEntity
import com.paisapulse.app.data.remote.CategoryApi
import com.paisapulse.app.data.remote.TransactionRequest
import com.paisapulse.app.data.utils.SmsParser
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TransactionRepository @Inject constructor(
    private val dao: TransactionDao,
    private val api: CategoryApi,
    @ApplicationContext private val context: Context
) {
    val allTransactions: Flow<List<TransactionEntity>> =
        dao.getAllTransactions()

    suspend fun addManualTransaction(
        amount: Double,
        description: String,
        category: String,
        isExpense: Boolean,
        date: Long
    ) {
        require(amount > 0 && amount.isFinite())

        dao.insertTransaction(
            TransactionEntity(
                amount = amount,
                description = description,
                category = category.ifBlank { "Other" },
                isExpense = isExpense,
                date = date,
                source = "manual"
            )
        )
    }

    suspend fun processCapturedTransaction(
        rawText: String,
        source: String
    ): Boolean {
        require(rawText.isNotBlank())

        val receivedDate = LocalDate.now().toString()

        Log.i(
            "PaisaPulse",
            "Calling category API source=$source chars=${rawText.length}"
        )

        val transaction: TransactionEntity? = try {
            val response = api.processTransaction(
                TransactionRequest(
                    raw_sms = rawText,
                    device_id = deviceId(),
                    source = source,
                    received_date = receivedDate
                )
            )

            Log.i(
                "PaisaPulse",
                "API response category=${response.category} " +
                        "confidence=${response.confidence_score}"
            )

            val amountValid = response.amount > 0 && response.amount.isFinite()
            val confidenceValid = response.confidence_score in 0.80..1.0
            val merchantPresent = response.merchant.isNotBlank()
            val categoryPresent = response.category.isNotBlank()

            if (amountValid && confidenceValid && merchantPresent && categoryPresent) {
                val parsedDate = runCatching {
                    LocalDate.parse(response.date)
                        .atStartOfDay(ZoneId.systemDefault())
                        .toInstant()
                        .toEpochMilli()
                }.getOrNull() ?: System.currentTimeMillis()

                val fingerprint = hash(
                    listOf(
                        response.amount.toBigDecimal()
                            .stripTrailingZeros()
                            .toPlainString(),
                        response.merchant.trim().lowercase(),
                        response.category.trim().lowercase(),
                        response.is_debit.toString(),
                        response.date
                    ).joinToString("|")
                )

                TransactionEntity(
                    amount = response.amount,
                    description = response.merchant,
                    category = response.category,
                    isExpense = response.is_debit,
                    date = parsedDate,
                    source = source,
                    smsFingerprint = fingerprint,
                    aiConfidence = response.confidence_score
                )
            } else {
                Log.w(
                    "PaisaPulse",
                    "API response rejected amountValid=$amountValid " +
                            "confidence=${response.confidence_score} " +
                            "confidenceValid=$confidenceValid " +
                            "merchantPresent=$merchantPresent " +
                            "categoryPresent=$categoryPresent. Using local fallback parser."
                )
                parseLocalTransaction(rawText, source)
            }
        } catch (exception: Exception) {
            Log.w(
                "PaisaPulse",
                "Category API processing failed (${exception.message}). Using local fallback parser.",
                exception
            )
            parseLocalTransaction(rawText, source)
        }

        if (transaction == null) {
            Log.e("PaisaPulse", "Failed to parse transaction both via API and local fallback.")
            return false
        }

        val rowId = dao.insertTransaction(transaction)
        Log.i("PaisaPulse", "Room insert source=$source rowId=$rowId category=${transaction.category}")

        return rowId != -1L
    }

    private fun parseLocalTransaction(rawText: String, source: String): TransactionEntity? {
        val parsed = SmsParser.parseTransaction(rawText) ?: return null

        val dateStr = LocalDate.now().toString()
        val fingerprint = hash(
            listOf(
                parsed.amount.toBigDecimal()
                    .stripTrailingZeros()
                    .toPlainString(),
                parsed.merchant.trim().lowercase(),
                parsed.category.trim().lowercase(),
                parsed.isExpense.toString(),
                dateStr
            ).joinToString("|")
        )

        return TransactionEntity(
            amount = parsed.amount,
            description = parsed.merchant,
            category = parsed.category,
            isExpense = parsed.isExpense,
            date = parsed.date,
            source = source,
            smsFingerprint = fingerprint,
            aiConfidence = parsed.confidence
        )
    }

    suspend fun updateTransaction(transaction: TransactionEntity) {
        dao.updateTransaction(transaction)
    }

    suspend fun deleteTransaction(id: Int) {
        dao.deleteById(id)
    }

    private fun deviceId(): String {
        val androidId = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ANDROID_ID
        ) ?: "unknown"

        return hash(androidId)
    }

    private fun hash(value: String): String {
        return MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray())
            .joinToString("") {
                "%02x".format(it)
            }
    }
}