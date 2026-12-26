package com.paisapulse.app

import com.paisapulse.app.data.utils.SmsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsParserTest {
    @Test
    fun recognizesDebitTransactionSms() {
        assertTrue(SmsParser.isLikelyTransaction("HDFC: Rs 500.00 debited for UPI payment to Zomato."))
    }

    @Test
    fun ignoresNonFinancialSms() {
        assertFalse(SmsParser.isLikelyTransaction("Your OTP is 123456. Do not share it."))
    }

    @Test
    fun parsesDebitTransactionSms() {
        val parsed = SmsParser.parseTransaction("HDFC: Rs 500.00 debited for UPI payment to Zomato.")
        assertNotNull(parsed)
        assertEquals(500.0, parsed!!.amount, 0.01)
        assertTrue(parsed.isExpense)
        assertEquals("Zomato", parsed.merchant)
        assertEquals("Food & Dining", parsed.category)
    }

    @Test
    fun parsesCreditTransactionSms() {
        val parsed = SmsParser.parseTransaction("Your A/C XX5678 credited by Rs 15000.00 on 26Dec26 - Salary Dec.")
        assertNotNull(parsed)
        assertEquals(15000.0, parsed!!.amount, 0.01)
        assertFalse(parsed.isExpense)
        assertEquals("Income", parsed.category)
    }
}
