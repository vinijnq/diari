package com.vinijnq.diari.lock

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class LockTest {
    private var time = 0L
    private var phoneHasLock = true
    private val saved = RuntimeEnvironment.getApplication().getSharedPreferences("teste", Context.MODE_PRIVATE)
    private fun start() = Lock(saved, { phoneHasLock }, { time })

    private fun Lock.leaveFor(millis: Long) {
        appLeft()
        time += millis
        appReturned()
    }

    @Test
    fun `off, it never closes`() {
        val lock = start()
        assertFalse(lock.isClosed)
        lock.leaveFor(1_000_000)
        assertFalse(lock.isClosed)
    }

    @Test
    fun `on, a new start is closed until it is him`() {
        start().turn(true)
        val lock = start()
        assertTrue(lock.isClosed)
        lock.asks()
        lock.answered(false)
        assertTrue(lock.isClosed)
        lock.asks()
        lock.answered(true)
        assertFalse(lock.isClosed)
    }

    @Test
    fun `a short way out stays open and a long one closes`() {
        val lock = start()
        lock.turn(true)
        lock.leaveFor(Lock.PATIENCE - 1)
        assertFalse(lock.isClosed)
        lock.leaveFor(Lock.PATIENCE)
        assertTrue(lock.isClosed)
    }

    @Test
    fun `the phone's own screen over the app is not leaving it, but leaving while it asks is`() {
        val lock = start()
        lock.turn(true)
        lock.asks()
        lock.appLeft()
        time += 60_000
        lock.answered(true)
        lock.appReturned()
        assertFalse(lock.isClosed)

        lock.asks()
        lock.appLeft()
        lock.answered(false)
        time += 60_000
        lock.appReturned()
        assertTrue(lock.isClosed)
    }

    @Test
    fun `a phone that lost its PIN never keeps him out`() {
        val lock = start()
        lock.turn(true)
        lock.leaveFor(60_000)
        assertTrue(lock.isClosed)
        phoneHasLock = false
        lock.leaveFor(60_000)
        assertFalse(lock.isClosed)
        assertFalse(start().isClosed)
    }
}
