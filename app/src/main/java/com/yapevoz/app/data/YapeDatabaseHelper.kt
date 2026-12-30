package com.yapevoz.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class YapeDatabaseHelper(context: Context) : SQLiteOpenHelper(
    context,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_PAYMENTS (
                $COL_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_SENDER TEXT NOT NULL,
                $COL_AMOUNT_CENTS INTEGER NOT NULL,
                $COL_TIMESTAMP INTEGER NOT NULL,
                $COL_RAW_TEXT TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_payments_timestamp ON $TABLE_PAYMENTS($COL_TIMESTAMP DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future migrations go here
    }

    fun insertPayment(payment: YapePayment): YapePayment {
        val values = ContentValues().apply {
            put(COL_SENDER, payment.senderName)
            put(COL_AMOUNT_CENTS, payment.amountCents)
            put(COL_TIMESTAMP, payment.timestampMillis)
            put(COL_RAW_TEXT, payment.rawText)
        }
        val id = writableDatabase.insert(TABLE_PAYMENTS, null, values)
        return payment.copy(id = id)
    }

    fun getAllPayments(): List<YapePayment> {
        val result = mutableListOf<YapePayment>()
        readableDatabase.query(
            TABLE_PAYMENTS,
            arrayOf(COL_ID, COL_SENDER, COL_AMOUNT_CENTS, COL_TIMESTAMP, COL_RAW_TEXT),
            null,
            null,
            null,
            null,
            "$COL_TIMESTAMP DESC, $COL_ID DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result.add(
                    YapePayment(
                        id = cursor.getLong(0),
                        senderName = cursor.getString(1),
                        amountCents = cursor.getLong(2),
                        timestampMillis = cursor.getLong(3),
                        rawText = cursor.getString(4)
                    )
                )
            }
        }
        return result
    }

    fun clearAll() {
        writableDatabase.delete(TABLE_PAYMENTS, null, null)
    }

    companion object {
        private const val DATABASE_NAME = "yapevoz.db"
        private const val DATABASE_VERSION = 1

        private const val TABLE_PAYMENTS = "yape_payments"
        private const val COL_ID = "id"
        private const val COL_SENDER = "sender_name"
        private const val COL_AMOUNT_CENTS = "amount_cents"
        private const val COL_TIMESTAMP = "timestamp_millis"
        private const val COL_RAW_TEXT = "raw_text"
    }
}
