package com.phoesai.waifuagent.data.memory

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaifuRepositoryLockOrderTest {

    @Test
    fun `local wipe runs under lock and afterWipe runs after lock is released`() = runTest {
        val lock = Mutex()
        val events = mutableListOf<String>()

        val result = runLockSafeWipe(
            lock = lock,
            localWipe = {
                assertTrue("lock must be held during local wipe", lock.isLocked)
                events += "localWipe"
                DbResult.Success(4)
            },
            afterWipe = { res ->
                assertFalse("lock must be released before afterWipe callback", lock.isLocked)
                assertEquals(DbResult.Success(4), res)
                events += "afterWipe"
            },
        )

        assertEquals(DbResult.Success(4), result)
        assertEquals(listOf("localWipe", "afterWipe"), events)
        assertFalse(lock.isLocked)
    }

    @Test
    fun `afterWipe still runs outside lock on DbResult Failure`() = runTest {
        val lock = Mutex()
        var callbackSawUnlocked = false
        var callbackResult: DbResult<Int>? = null

        val failure = DbResult.Failure("disk full")
        val result = runLockSafeWipe(
            lock = lock,
            localWipe = {
                assertTrue(lock.isLocked)
                failure
            },
            afterWipe = { res ->
                callbackSawUnlocked = !lock.isLocked
                callbackResult = res
            },
        )

        assertEquals(failure, result)
        assertTrue(callbackSawUnlocked)
        assertEquals(failure, callbackResult)
        assertFalse(lock.isLocked)
    }

    @Test
    fun `lock is released and afterWipe is skipped when localWipe throws`() = runTest {
        val lock = Mutex()
        var afterCalled = false

        val thrown = runCatching {
            runLockSafeWipe<Unit>(
                lock = lock,
                localWipe = {
                    assertTrue(lock.isLocked)
                    throw IllegalStateException("boom")
                },
                afterWipe = { afterCalled = true },
            )
        }.exceptionOrNull()

        assertTrue(thrown is IllegalStateException)
        assertFalse(afterCalled)
        assertFalse(lock.isLocked)
    }
}
