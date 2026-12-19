package com.example.waterreminder.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.waterreminder.data.*
import kotlinx.coroutines.launch

/** 设置和图鉴共用同一套外观偏好，不持久化派生的解锁结果。 */
internal class BayViewModel(private val records: WaterRecordRepository) : ViewModel() {
    val totals = records.allDailyTotals()
    fun save(options: DisplayOptions) {
        viewModelScope.launch { records.saveOptions(options) }
    }

    companion object {
        fun factory(context: Context) = viewModelFactory {
            initializer { BayViewModel(WaterRecordRepository.from(context.applicationContext)) }
        }
    }
}
