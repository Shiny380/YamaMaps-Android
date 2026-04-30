package com.example.mapapp.utils

import android.app.Activity
import android.location.Location
import com.google.android.gms.tasks.OnFailureListener
import com.google.android.gms.tasks.OnSuccessListener
import com.google.android.gms.tasks.Task
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executor

class AppLocationClientTest {
    @Test
    fun bindLastKnownLocationTaskForwardsSuccessfulResult() {
        val task = FakeLocationTask(result = null, failure = null)
        var successCalled = false
        var failureCalled = false

        bindLastKnownLocationTask(
            task = task,
            onSuccess = { successCalled = true },
            onFailure = { failureCalled = true },
        )

        assertTrue(successCalled)
        assertFalse(failureCalled)
        assertSame(task, task.successListenerTarget)
        assertSame(task, task.failureListenerTarget)
    }

    @Test
    fun bindLastKnownLocationTaskForwardsFailure() {
        val expectedFailure = IllegalStateException("boom")
        val task = FakeLocationTask(result = null, failure = expectedFailure)
        var successCalled = false
        var receivedFailure: Exception? = null

        bindLastKnownLocationTask(
            task = task,
            onSuccess = { successCalled = true },
            onFailure = { exception -> receivedFailure = exception },
        )

        assertFalse(successCalled)
        assertSame(expectedFailure, receivedFailure)
        assertSame(task, task.successListenerTarget)
        assertSame(task, task.failureListenerTarget)
    }
}

private class FakeLocationTask(
    private val result: Location?,
    private val failure: Exception?,
) : Task<Location>() {
    var successListenerTarget: FakeLocationTask? = null
    var failureListenerTarget: FakeLocationTask? = null

    override fun addOnFailureListener(listener: OnFailureListener): Task<Location> {
        failureListenerTarget = this
        failure?.let(listener::onFailure)
        return this
    }

    override fun addOnFailureListener(
        activity: Activity,
        listener: OnFailureListener,
    ): Task<Location> = addOnFailureListener(listener)

    override fun addOnFailureListener(
        executor: Executor,
        listener: OnFailureListener,
    ): Task<Location> = addOnFailureListener(listener)

    override fun addOnSuccessListener(listener: OnSuccessListener<in Location>): Task<Location> {
        successListenerTarget = this
        if (failure == null) {
            listener.onSuccess(result)
        }
        return this
    }

    override fun addOnSuccessListener(
        activity: Activity,
        listener: OnSuccessListener<in Location>,
    ): Task<Location> = addOnSuccessListener(listener)

    override fun addOnSuccessListener(
        executor: Executor,
        listener: OnSuccessListener<in Location>,
    ): Task<Location> = addOnSuccessListener(listener)

    override fun getException(): Exception? = failure

    override fun getResult(): Location? = result

    override fun <X : Throwable?> getResult(exceptionType: Class<X>): Location? {
        if (failure != null && exceptionType.isInstance(failure)) {
            val typedFailure = exceptionType.cast(failure)
            if (typedFailure != null) {
                throw typedFailure
            }
        }
        return result
    }

    override fun isCanceled(): Boolean = false

    override fun isComplete(): Boolean = true

    override fun isSuccessful(): Boolean = failure == null
}
