package com.example.smsbudgetindia

import android.app.Application
import com.example.smsbudgetindia.llm.LiteRtModelDownloadManager

class SmsBudgetApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        LiteRtModelDownloadManager.getInstance(this).ensureModelDownload()
    }
}
