package com.example.smsbudgetindia

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.smsbudgetindia.BuildConfig
import com.example.smsbudgetindia.data.BudgetAnalyzer
import com.example.smsbudgetindia.data.BudgetUiState
import com.example.smsbudgetindia.data.SmsBudgetRepository
import com.example.smsbudgetindia.llm.LiteRtModelDownloadManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BudgetViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = SmsBudgetRepository.getInstance(application)
    private val modelDownloadManager = LiteRtModelDownloadManager.getInstance(application)
    private val _uiState = MutableStateFlow(
        BudgetUiState(
            realtimeSmsAvailable = BuildConfig.REALTIME_SMS_ENABLED,
        ),
    )
    val uiState = _uiState.asStateFlow()

    init {
        refreshModelState()
        modelDownloadManager.ensureModelDownload()

        viewModelScope.launch {
            repository.observeTransactions().collectLatest { transactions ->
                _uiState.update { current ->
                    current.copy(
                        transactions = transactions,
                        summary = BudgetAnalyzer.summarize(
                            transactions = transactions,
                            plannedIncome = current.monthlyIncomeInput.toDoubleOrNull(),
                        ),
                        llmEnabled = repository.isLlmEnabled(),
                        llmModelDownloadState = modelDownloadManager.getState(),
                    )
                }
            }
        }
    }

    fun updateMonthlyIncome(input: String) {
        val sanitized = input
            .filter { it.isDigit() || it == '.' }
            .take(10)

        _uiState.update { current ->
            current.copy(
                monthlyIncomeInput = sanitized,
                summary = BudgetAnalyzer.summarize(
                    transactions = current.transactions,
                    plannedIncome = sanitized.toDoubleOrNull(),
                ),
            )
        }
    }

    fun setSmsPermissionsGranted(granted: Boolean) {
        _uiState.update { current ->
            current.copy(smsPermissionsGranted = granted)
        }
    }

    fun importBackupFile(
        uri: Uri,
        displayName: String?,
    ) {
        if (_uiState.value.isLoading) {
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    importSummaryMessage = null,
                )
            }

            runCatching {
                repository.importBackupFile(uri)
            }.onSuccess { result ->
                val fileLabel = displayName?.takeIf { it.isNotBlank() } ?: "the selected backup"
                _uiState.update { current ->
                    current.copy(
                        importSummaryMessage = "Imported ${result.importedMessageCount} SMS messages from $fileLabel and detected ${result.detectedTransactionCount} budget transactions.",
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        errorMessage = throwable.message ?: "Failed to import the selected backup.",
                    )
                }
            }

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    llmEnabled = repository.isLlmEnabled(),
                    llmModelDownloadState = modelDownloadManager.getState(),
                )
            }
        }
    }

    fun reprocessImportedData() {
        if (_uiState.value.isLoading) {
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    errorMessage = null,
                    importSummaryMessage = null,
                )
            }

            runCatching {
                repository.reprocessImportedTransactions()
            }.onSuccess { transactions ->
                _uiState.update { current ->
                    current.copy(
                        importSummaryMessage = if (transactions.isEmpty()) {
                            "No imported transactions are available yet. Import an SMS backup XML first."
                        } else {
                            "Reprocessed ${transactions.size} imported transactions with the latest parser and model settings."
                        },
                    )
                }
            }.onFailure { throwable ->
                _uiState.update {
                    it.copy(
                        errorMessage = throwable.message ?: "Failed to reprocess imported transactions.",
                    )
                }
            }

            _uiState.update { current ->
                current.copy(
                    isLoading = false,
                    llmEnabled = repository.isLlmEnabled(),
                    llmModelDownloadState = modelDownloadManager.getState(),
                )
            }
        }
    }

    fun updateAutoDownloadEnabled(enabled: Boolean) {
        modelDownloadManager.setAutoDownloadEnabled(enabled)
        if (enabled) {
            modelDownloadManager.ensureModelDownload()
        }
        refreshModelState()
    }

    fun updateAllowMeteredDownload(enabled: Boolean) {
        modelDownloadManager.setAllowMeteredDownload(enabled)
        if (_uiState.value.llmModelDownloadState.autoDownloadEnabled) {
            modelDownloadManager.restartDownloadIfNeeded()
        }
        refreshModelState()
    }

    fun downloadModelNow() {
        runCatching {
            modelDownloadManager.ensureModelDownload(force = true)
        }.onFailure { throwable ->
            _uiState.update { current ->
                current.copy(errorMessage = throwable.message ?: "Failed to start model download.")
            }
        }
        refreshModelState()
    }

    fun refreshModelState() {
        _uiState.update { current ->
            current.copy(
                llmEnabled = repository.isLlmEnabled(),
                llmModelDownloadState = modelDownloadManager.getState(),
            )
        }
    }

    fun onModelDownloadBroadcast(downloadId: Long?) {
        modelDownloadManager.reconcileDownload(downloadId)
        refreshModelState()
    }
}
