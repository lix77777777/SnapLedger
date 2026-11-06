package com.codefield.snapledger

import android.content.Context
import android.content.pm.ApplicationInfo
import com.codefield.snapledger.data.LedgerRepository
import com.codefield.snapledger.data.SettingsStore
import com.codefield.snapledger.data.db.LedgerDatabase
import com.codefield.snapledger.remote.FrankfurterApi
import com.codefield.snapledger.system.DocumentWriter
import com.codefield.snapledger.system.ImageSharer
import com.codefield.snapledger.system.LocationProvider
import com.codefield.snapledger.system.RateUpdater
import com.codefield.snapledger.system.ReviewReminder
import com.codefield.snapledger.system.ScreenshotReader
import com.codefield.snapledger.system.ScreenshotStore
import com.codefield.snapledger.system.TextScanner

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val debuggable = appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0

    private val database by lazy { LedgerDatabase.create(appContext) }
    val repository: LedgerRepository by lazy { LedgerRepository(database.entryDao(), database.rateDao()) }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val rateUpdater: RateUpdater by lazy { RateUpdater(FrankfurterApi(), repository) }
    val screenshots: ScreenshotStore by lazy { ScreenshotStore(appContext) }
    val screenshotReader: ScreenshotReader by lazy { ScreenshotReader(screenshots, TextScanner(), debug = debuggable) }
    val reviewReminder: ReviewReminder by lazy { ReviewReminder(appContext) }
    val imageSharer: ImageSharer by lazy { ImageSharer(appContext) }
    val documentWriter: DocumentWriter by lazy { DocumentWriter(appContext) }
    val locationProvider: LocationProvider by lazy { LocationProvider(appContext) }
}
