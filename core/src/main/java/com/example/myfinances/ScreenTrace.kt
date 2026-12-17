package com.example.myfinances

import android.os.Trace
import android.view.View
import androidx.core.view.doOnPreDraw
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Symetryczny helper do śledzenia sekcji międzyramkowych (API 29+, projekt ma minSdk = 31)
 * w wariantach Jetpack Compose i Android Views / XML.
 *
 * Używa [Trace.beginAsyncSection] / [Trace.endAsyncSection], dzięki czemu nie zakłóca
 * synchronicznego stosu sekcji [Trace.beginSection] w Perfetto / Android Studio Profilerze.
 */
object ScreenTrace {
    private val nextCookie = AtomicInteger(1)

    class Handle internal constructor(
        private val sectionName: String,
        private val cookie: Int
    ) {
        private val ended = AtomicBoolean(false)

        fun end() {
            if (ended.compareAndSet(false, true)) {
                Trace.endAsyncSection(sectionName, cookie)
            }
        }
    }

    /** Rozpoczyna sekcję asynchroniczną czasu pojawienia się ekranu do pierwszej klatki. */
    fun beginFirstDraw(screenName: String): Handle = begin("Screen_${screenName}_FirstDraw")

    /** Rozpoczyna sekcję asynchroniczną aktywnego czasu życia ekranu (od utworzenia do zniszczenia). */
    fun beginVisible(screenName: String): Handle = begin("Screen_${screenName}_Visible")

    private fun begin(sectionName: String): Handle {
        val cookie = nextCookie.getAndIncrement()
        Trace.beginAsyncSection(sectionName, cookie)
        return Handle(sectionName, cookie)
    }

    /**
     * Kończy [handle] po zatwierdzeniu pierwszej klatki widoku [view] (commit do renderera).
     * Jeśli ekran zostanie zniszczony wcześniej, wywołanie [Handle.end] bezpiecznie domknie sekcję.
     */
    fun endOnFirstFrameCommit(view: View, handle: Handle) {
        view.doOnPreDraw {
            val observer = view.viewTreeObserver
            if (observer.isAlive) {
                observer.registerFrameCommitCallback {
                    handle.end()
                }
            } else {
                handle.end()
            }
        }
    }
}
