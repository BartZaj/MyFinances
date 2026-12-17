package com.example.myfinances

import android.app.Application
import com.google.android.material.color.DynamicColors

class MyFinancesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}