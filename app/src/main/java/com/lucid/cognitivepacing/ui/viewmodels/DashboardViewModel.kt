package com.lucid.cognitivepacing.ui.viewmodels

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lucid.cognitivepacing.data.InterventionLogEntity
import com.lucid.cognitivepacing.data.LucidDatabase
import com.lucid.cognitivepacing.engine.HeuristicEngine
import com.lucid.cognitivepacing.services.LucidAccessibilityService
import com.lucid.cognitivepacing.services.LucidPacingService
import com.lucid.cognitivepacing.ui.components.AppDisplayItem
import com.lucid.cognitivepacing.utils.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive

data class DashboardUiState(
    val activeRawPackage: String = "Detecting...",
    val activeAppName: String = "Detecting...",
    val totalScrolls: Int = 0,
    val totalTyping: Int = 0,
    val appDisplayList: List<AppDisplayItem> = emptyList(),
    val isAccessibilityActive: Boolean = false,
    val showResetConfirmationDialog: Boolean = false,
    val loadInfo: CognitiveLoadInfo = computeCognitiveLoad(0, 60, 0),
    val isCooldownActive: Boolean = false,
    val cooldownRemainingMs: Long = 0L,
    val isPaused: Boolean = false,
    val pauseRemainingMs: Long = 0L,
    val interventionLogs: List<InterventionLogEntity> = emptyList(),
    val showSettingsScreen: Boolean = false
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {

    private val _showResetDialog = MutableStateFlow(false)
    private val _showSettingsScreen = MutableStateFlow(false)

    private val activePkgFlow: Flow<String> = flow {
        while (currentCoroutineContext().isActive) {
            val serviceFlow = LucidPacingService.currentPackageFlow()
            if (serviceFlow != null) {
                emitAll(serviceFlow)
            } else {
                emit("Detecting...")
                delay(1000)
            }
        }
    }.distinctUntilChanged()

    private val engineStateTimerFlow: Flow<Long> = flow {
        while (currentCoroutineContext().isActive) {
            emit(System.currentTimeMillis())
            delay(2000)
        }
    }

    val uiState: StateFlow<DashboardUiState> = run {
        val appContext = getApplication<Application>().applicationContext
        val db = LucidDatabase.getDatabase(appContext)

        val logsFlow = flow {
            while (currentCoroutineContext().isActive) {
                try {
                    val logs = db.interventionLogDao().getRecentLogs(10)
                    emit(logs)
                } catch (_: Exception) {
                    emit(emptyList())
                }
                delay(3000)
            }
        }

        combine(
            LucidAccessibilityService.scrollCount,
            LucidAccessibilityService.typingCount,
            LucidAccessibilityService.appEventStats,
            activePkgFlow,
            _showResetDialog,
            _showSettingsScreen,
            engineStateTimerFlow,
            logsFlow
        ) { args ->
            val scrolls = args[0] as Int
            val typing = args[1] as Int
            @Suppress("UNCHECKED_CAST")
            val appStatsMap = args[2] as Map<String, LucidAccessibilityService.Companion.AppEventCount>
            val rawActivePkg = args[3] as String
            val showResetDialog = args[4] as Boolean
            val showSettings = args[5] as Boolean
            @Suppress("UNCHECKED_CAST")
            val logs = args[7] as List<InterventionLogEntity>

            val accessibilityActive = PermissionUtils.hasAccessibilityPermission(
                appContext,
                LucidAccessibilityService::class.java
            )

            val activeAppName = UiIgnoreList.getCleanActiveAppName(appContext, rawActivePkg)

            val filteredList = appStatsMap
                .filter { (pkg, _) -> !UiIgnoreList.isIgnoredForUi(appContext, pkg) }
                .map { (pkg, counts) ->
                    val appInfo = AppInfoCache.getAppInfo(appContext, pkg)
                    AppDisplayItem(
                        packageName = pkg,
                        appName = appInfo.appName,
                        icon = appInfo.icon,
                        bitmap = appInfo.bitmap,
                        scrollCount = counts.scrolls,
                        typingCount = counts.typing
                    )
                }
                .sortedByDescending { it.scrollCount + it.typingCount }

            val dummyEngine = HeuristicEngine(appContext)
            val loadInfo = computeCognitiveLoad(scrolls, 60, typing)
            val isCooldownActive = dummyEngine.isCooldownActive()
            val cooldownRemainingMs = dummyEngine.getRemainingCooldownMs()
            val isPaused = PauseManager.isPaused(appContext)
            val pauseRemainingMs = PauseManager.getPauseRemainingMs(appContext)

            DashboardUiState(
                activeRawPackage = rawActivePkg,
                activeAppName = activeAppName,
                totalScrolls = scrolls,
                totalTyping = typing,
                appDisplayList = filteredList,
                isAccessibilityActive = accessibilityActive,
                showResetConfirmationDialog = showResetDialog,
                loadInfo = loadInfo,
                isCooldownActive = isCooldownActive,
                cooldownRemainingMs = cooldownRemainingMs,
                isPaused = isPaused,
                pauseRemainingMs = pauseRemainingMs,
                interventionLogs = logs,
                showSettingsScreen = showSettings
            )
        }.flowOn(Dispatchers.Default)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DashboardUiState()
        )
    }

    fun requestResetStats() {
        _showResetDialog.value = true
    }

    fun dismissResetDialog() {
        _showResetDialog.value = false
    }

    fun confirmResetStats() {
        _showResetDialog.value = false
        LucidAccessibilityService.resetCounters(getApplication<Application>().applicationContext)
    }

    fun pausePacing(hours: Int) {
        val appContext = getApplication<Application>().applicationContext
        if (hours >= 24) {
            PauseManager.pauseUntilTomorrow(appContext)
        } else {
            PauseManager.pauseForHours(appContext, hours)
        }
    }

    fun resumePacing() {
        PauseManager.resume(getApplication<Application>().applicationContext)
    }

    fun openSettings() {
        _showSettingsScreen.value = true
    }

    fun closeSettings() {
        _showSettingsScreen.value = false
    }
}
