package com.example.smsbudgetindia

import android.Manifest
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.smsbudgetindia.ui.BudgetScreen
import com.example.smsbudgetindia.ui.theme.SmsBudgetIndiaTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SmsBudgetIndiaTheme {
                val budgetViewModel: BudgetViewModel = viewModel()
                val state by budgetViewModel.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current
                val smsPermissionGranted = context.hasRealtimeSmsPermissions()

                val importBackupLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument(),
                ) { uri: Uri? ->
                    uri?.let { selectedUri ->
                        budgetViewModel.importBackupFile(
                            uri = selectedUri,
                            displayName = context.resolveDisplayName(selectedUri),
                        )
                    }
                }

                val realtimeSmsPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestMultiplePermissions(),
                ) {
                    budgetViewModel.setSmsPermissionsGranted(context.hasRealtimeSmsPermissions())
                }

                LaunchedEffect(state.realtimeSmsAvailable, smsPermissionGranted) {
                    budgetViewModel.setSmsPermissionsGranted(
                        granted = state.realtimeSmsAvailable && smsPermissionGranted,
                    )
                }

                DisposableEffect(context, budgetViewModel) {
                    val receiver = object : BroadcastReceiver() {
                        override fun onReceive(
                            receiverContext: Context,
                            intent: Intent,
                        ) {
                            if (intent.action == DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                                budgetViewModel.onModelDownloadBroadcast(
                                    intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                                        .takeIf { it >= 0L },
                                )
                            }
                        }
                    }

                    ContextCompat.registerReceiver(
                        context,
                        receiver,
                        IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
                        ContextCompat.RECEIVER_NOT_EXPORTED,
                    )

                    onDispose {
                        context.unregisterReceiver(receiver)
                    }
                }

                BudgetScreen(
                    state = state,
                    onImportBackup = {
                        importBackupLauncher.launch(
                            arrayOf(
                                "application/xml",
                                "text/xml",
                                "application/octet-stream",
                                "*/*",
                            ),
                        )
                    },
                    onRefresh = {
                        budgetViewModel.reprocessImportedData()
                    },
                    onMonthlyIncomeChanged = budgetViewModel::updateMonthlyIncome,
                    onAutoDownloadChanged = budgetViewModel::updateAutoDownloadEnabled,
                    onAllowMeteredDownloadChanged = budgetViewModel::updateAllowMeteredDownload,
                    onDownloadModelNow = budgetViewModel::downloadModelNow,
                    onRequestRealtimeSmsPermissions = {
                        realtimeSmsPermissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.RECEIVE_SMS,
                                Manifest.permission.READ_SMS,
                            ),
                        )
                    },
                )
            }
        }
    }

    private fun Context.resolveDisplayName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) {
                return cursor.getString(nameIndex)
            }
        }

        return uri.lastPathSegment
    }

    private fun Context.hasRealtimeSmsPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.RECEIVE_SMS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }
}
