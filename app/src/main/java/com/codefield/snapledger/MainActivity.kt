package com.codefield.snapledger

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.IntentCompat
import com.codefield.snapledger.system.ReviewReminder
import com.codefield.snapledger.ui.LedgerViewModel
import com.codefield.snapledger.ui.SnapLedgerApp
import com.codefield.snapledger.ui.common.SnapLedgerTheme
import java.time.YearMonth

class MainActivity : ComponentActivity() {
    private val viewModel: LedgerViewModel by viewModels { LedgerViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            receiveShared(intent)
            openReview(intent)
        }
        setContent {
            SnapLedgerTheme {
                SnapLedgerApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        receiveShared(intent)
        openReview(intent)
    }

    private fun openReview(intent: Intent) {
        val month = intent.getStringExtra(ReviewReminder.EXTRA_MONTH) ?: return
        runCatching { YearMonth.parse(month) }.getOrNull()?.let(viewModel::openReview)
    }

    private fun receiveShared(intent: Intent) {
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        viewModel.importImages(uris)
    }
}
