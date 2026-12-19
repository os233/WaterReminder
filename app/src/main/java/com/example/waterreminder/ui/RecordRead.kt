package com.example.waterreminder.ui

import android.database.sqlite.SQLiteException
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

/** 重试或切换查询时丢弃旧值，存储错误不能伪装成没有记录。 */
@Composable
internal fun <T> Flow<List<T>>.collectRecords(retry: Int, onError: () -> Unit): List<T>? {
    val report = rememberUpdatedState(onError)
    return key(this, retry) {
        remember {
            catch { error ->
                if (error !is SQLiteException) throw error
                report.value()
            }
        }.collectAsStateWithLifecycle(initialValue = null).value
    }
}
