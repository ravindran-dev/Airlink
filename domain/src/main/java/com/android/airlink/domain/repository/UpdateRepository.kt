package com.android.airlink.domain.repository

import com.android.airlink.domain.model.UpdateState
import kotlinx.coroutines.flow.StateFlow

/** Finds and downloads new versions of the app. Android's own installer puts them in place. */
interface UpdateRepository {
    val state: StateFlow<UpdateState>

    /** Does nothing while an update is downloading or ready to install. */
    suspend fun check()

    /** Downloads the update that was found. Cancelling keeps what has arrived, for the next try. */
    suspend fun download()
}
