package com.truegallery.app

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _faces = MutableStateFlow(prefs.getBoolean("faces", false))
    private val _columns = MutableStateFlow(prefs.getInt("columns", 4))

    /** Face grouping is off until the user turns it on. */
    val faces: StateFlow<Boolean> = _faces.asStateFlow()
    val columns: StateFlow<Int> = _columns.asStateFlow()

    fun setFaces(on: Boolean) {
        prefs.edit { putBoolean("faces", on) }
        _faces.value = on
    }

    fun setColumns(count: Int) {
        prefs.edit { putInt("columns", count) }
        _columns.value = count
    }
}
