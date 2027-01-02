package com.phoneagent.app

import com.phoneagent.app.data.BackupCrypto
import com.phoneagent.app.data.TaskReminderHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class SecurityBackupSnoozeV63Test {

    private val utc = TimeZone.getTimeZone("UTC")

    @Test
    fun `backup encrypt then decrypt roundtrip`() {
        val plain = """{"formatVersion":2,"memories":["sir"]}"""
        val enc = BackupCrypto.encrypt(plain, "parol123")
        assertTrue(BackupCrypto.isEncrypted(enc))
        assertFalse(enc.contains("memories"))
        assertEquals(plain, BackupCrypto.decrypt(enc, "parol123").getOrThrow())
    }

    @Test
    fun `wrong password fails`() {
        val enc = BackupCrypto.encrypt("hello", "parol123")
        assertTrue(BackupCrypto.decrypt(enc, "boshqa999").isFailure)
    }

    @Test
    fun `tampered ciphertext fails`() {
        val enc = BackupCrypto.encrypt("hello world", "parol123")
        val tampered = enc.dropLast(6) + (if (enc.takeLast(6) == "AAAAAA") "BBBBBB" else "AAAAAA")
        assertTrue(BackupCrypto.decrypt(tampered, "parol123").isFailure)
    }

    @Test
    fun `plain json is not detected as encrypted and short password rejected`() {
        assertFalse(BackupCrypto.isEncrypted("""{"formatVersion":2}"""))
        assertTrue(runCatching { BackupCrypto.encrypt("x", "123") }.isFailure)
    }

    @Test
    fun `each encryption uses fresh salt and iv`() {
        assertTrue(BackupCrypto.encrypt("same", "parol123") != BackupCrypto.encrypt("same", "parol123"))
    }

    @Test
    fun `snooze adds 15 minutes`() {
        assertEquals(1_000L + 15 * 60_000L, TaskReminderHelper.computeSnoozeDue(1_000L))
    }

    @Test
    fun `custom due in future is kept exactly`() {
        val now = Calendar.getInstance(utc).apply { clear(); set(2030, Calendar.JANUARY, 1, 8, 0, 0) }.timeInMillis
        val due = TaskReminderHelper.computeCustomDue(2030, Calendar.JANUARY, 5, 14, 30, now, utc)
        val cal = Calendar.getInstance(utc).apply { timeInMillis = due }
        assertEquals(5, cal.get(Calendar.DAY_OF_MONTH))
        assertEquals(14, cal.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, cal.get(Calendar.MINUTE))
    }

    @Test
    fun `custom due in the past rolls to next day`() {
        val now = Calendar.getInstance(utc).apply { clear(); set(2030, Calendar.JANUARY, 5, 15, 0, 0) }.timeInMillis
        val due = TaskReminderHelper.computeCustomDue(2030, Calendar.JANUARY, 5, 14, 30, now, utc)
        val cal = Calendar.getInstance(utc).apply { timeInMillis = due }
        assertEquals(6, cal.get(Calendar.DAY_OF_MONTH))
        assertTrue(due > now)
    }
}
