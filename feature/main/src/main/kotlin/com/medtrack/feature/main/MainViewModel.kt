package com.medtrack.feature.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.medtrack.data.SettingsRepository
import com.medtrack.model.AppPreferences
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainState(
    val preferences: AppPreferences = AppPreferences(),
    val loaded: Boolean = false,
    val saving: Boolean = false,
    val error: String? = null,
)

@HiltViewModel
class MainViewModel @Inject constructor(private val repository: SettingsRepository,
    val exchange: com.medtrack.data.Exchange,
    val dashboard: com.medtrack.data.DashboardRepository,
    val finance: com.medtrack.data.FinanceRepository,
    val sales: com.medtrack.data.SalesRepository,
    val contacts: com.medtrack.data.ContactRepository) : ViewModel() {
    private val mutableState = MutableStateFlow(MainState())
    val state = mutableState.asStateFlow()
    init {
        viewModelScope.launch {
            try { repository.preferences.collect { p -> mutableState.update { it.copy(preferences = p, loaded = true) } } }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutableState.update { it.copy(error = "本地配置读取失败，请重启后重试。") } }
        }
    }
    fun updatePreferences(value: AppPreferences) {
        if (state.value.saving || !state.value.loaded) return
        mutableState.update { it.copy(saving = true, error = null) }
        viewModelScope.launch {
            try { repository.save(value) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { mutableState.update { it.copy(error = "保存失败，请检查名称及可用存储空间。") } }
            finally { mutableState.update { it.copy(saving = false) } }
        }
    }
}
