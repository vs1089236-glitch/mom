package com.example

import com.example.data.model.SuperDayConstants
import com.example.data.util.FormatUtils
import com.example.data.util.SecurityUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuperDayLogicTest {
    @Test
    fun passwordHash_verifiesCorrectly() {
        val salt = SecurityUtils.generateSaltHex()
        val hash = SecurityUtils.hashPassword("superday123", salt)
        assertTrue(SecurityUtils.verifyPassword("superday123", salt, hash))
        assertFalse(SecurityUtils.verifyPassword("wrongpass", salt, hash))
        assertNotEquals("superday123", hash)
    }

    @Test
    fun otpAndMobileValidation_workCorrectly() {
        val otp = SecurityUtils.generateOtp()
        assertEquals(6, otp.length)
        assertTrue(otp.all { it.isDigit() })

        assertTrue(SecurityUtils.isValidIndianMobile("9876543210"))
        assertFalse(SecurityUtils.isValidIndianMobile("12345"))
        assertEquals("******3210", SecurityUtils.maskMobile("9876543210"))
    }

    @Test
    fun commissionAndFormatting_matchSpec() {
        val deposit = 10_000L
        val commission = (deposit * SuperDayConstants.COMMISSION_RATE_PERCENT) / 100L
        assertEquals(800L, commission)
        assertEquals("₹10,000", FormatUtils.formatInr(deposit))
    }
}
