package com.auralis.app.utils.ui.prefs

import android.content.Context
import androidx.preference.Preference
import com.auralis.app.R

class LoadingPreference(context: Context) : Preference(context) {
    init {
        layoutResource = R.layout.item_loading
    }
}