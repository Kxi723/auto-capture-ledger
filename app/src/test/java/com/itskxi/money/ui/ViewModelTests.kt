package com.itskxi.money.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.RoomDatabase
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking

/**
 * Closes the database of a test after [viewModels] have stopped. They read on other threads, and a read that
 * meets a closed database makes whichever test runs next fail.
 */
fun RoomDatabase.closeAfter(vararg viewModels: ViewModel) {
    runBlocking { viewModels.forEach { it.viewModelScope.coroutineContext.job.cancelAndJoin() } }
    close()
}
