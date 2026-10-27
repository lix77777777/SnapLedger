package com.codefield.snapledger

import android.content.Context
import com.codefield.snapledger.data.LedgerRepository
import com.codefield.snapledger.data.SettingsStore
import com.codefield.snapledger.data.db.LedgerDatabase

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database by lazy { LedgerDatabase.create(appContext) }
    val repository: LedgerRepository by lazy { LedgerRepository(database.entryDao(), database.rateDao()) }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
}
