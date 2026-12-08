package com.sparsh.target

import com.sparsh.target.capture.TransactionParser
import com.sparsh.target.data.EntryType
import com.sparsh.target.domain.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ParserAndMoneyTest {

    @Test
    fun debitSms() {
        val t = TransactionParser.parse(
            "HDFC Bank",
            "Rs.1,250.00 debited from A/c XX1234 on 12-03-24 to VPA zomato@okicici (UPI Ref 12345). Avl Bal Rs 45,000.00",
        )
        assertNotNull(t)
        assertEquals(125_000L, t!!.amountPaise)
        assertEquals(EntryType.EXPENSE, t.direction)
        assertTrue(t.merchant.lowercase().contains("zomato"))
    }

    @Test
    fun creditUpi() {
        val t = TransactionParser.parse("Google Pay", "₹5,000 received from Rahul Sharma via UPI")
        assertNotNull(t)
        assertEquals(500_000L, t!!.amountPaise)
        assertEquals(EntryType.REVENUE, t.direction)
        assertEquals("Rahul Sharma", t.merchant)
    }

    @Test
    fun balanceIsNotTheAmount() {
        val t = TransactionParser.parse("SBI", "Your a/c balance is Rs 90,000. INR 2,000 credited by Acme Traders.")
        assertEquals(200_000L, t!!.amountPaise)
        assertEquals(EntryType.REVENUE, t.direction)
    }

    @Test
    fun otpAndRequestsAreRejected() {
        assertNull(TransactionParser.parse("Bank", "Your OTP for Rs 500 payment is 123456"))
        assertNull(TransactionParser.parse("PhonePe", "Rahul requested ₹500 from you"))
    }

    @Test
    fun indianGrouping() {
        assertEquals("₹3,00,00,000", Money.inr(3_000_000_000L))
        assertEquals("₹42,50,000", Money.inr(425_000_000L))
        assertEquals("-₹1,200", Money.inr(-120_000L))
        assertEquals("+₹18,400/day ahead", Money.perDayDelta(1_840_000L))
        assertEquals("-₹32,000/day behind", Money.perDayDelta(-3_200_000L))
        assertEquals("14.17%", Money.pct(14.1666))
    }
}
