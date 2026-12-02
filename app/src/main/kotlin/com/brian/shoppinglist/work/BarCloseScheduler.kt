package com.brian.shoppinglist.work

interface BarCloseScheduler {
    fun schedule(openUntil: String, delayMillis: Long)
    fun cancel()

    companion object {
        val NONE: BarCloseScheduler = object : BarCloseScheduler {
            override fun schedule(openUntil: String, delayMillis: Long) = Unit
            override fun cancel() = Unit
        }
    }
}
