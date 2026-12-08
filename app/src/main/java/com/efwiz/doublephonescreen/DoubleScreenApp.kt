package com.efwiz.doublephonescreen

import android.app.Application
import com.google.android.material.color.DynamicColors

class DoubleScreenApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}
