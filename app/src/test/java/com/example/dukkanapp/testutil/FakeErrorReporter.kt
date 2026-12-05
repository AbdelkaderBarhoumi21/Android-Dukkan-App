package com.example.dukkanapp.testutil

import com.example.dukkanapp.core.error.reporter.ErrorReporter

/** Remembers every reported throwable instead of logging it. */
class FakeErrorReporter : ErrorReporter {
    val reported = mutableListOf<Throwable>()

    override fun report(throwable: Throwable) {
        reported += throwable
    }
}