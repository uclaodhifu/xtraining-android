package com.kaigreen.xtraining

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.app.ActivityCompat
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaigreen.xtraining.data.HealthConnectionState
import com.kaigreen.xtraining.model.Day
import com.kaigreen.xtraining.ui.RootScreen
import com.kaigreen.xtraining.ui.XTrainingViewModel
import com.kaigreen.xtraining.ui.theme.XTrainingTheme
import java.util.Locale

class MainActivity : ComponentActivity() {
    private val viewModel: XTrainingViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val isZh = Locale.getDefault().language.startsWith("zh")

            // Android 13+ 通知权限申请（用于休息倒计时与周期提醒）
            val notifPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { /* 拒绝也不闪退 */ }

            // Android 10+ 健身运动权限申请（用于国行手机硬件 TYPE_STEP_COUNTER 计步）
            val activityRecognitionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                if (granted) {
                    viewModel.refreshHealthAndSampleSteps()
                } else {
                    val canAskAgain = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        ActivityCompat.shouldShowRequestPermissionRationale(
                            this,
                            Manifest.permission.ACTIVITY_RECOGNITION
                        )
                    } else true
                    if (!canAskAgain) {
                        viewModel.showToast(
                            if (isZh) "请在系统设置中允许「健身运动」权限以记录步数"
                            else "Allow Physical Activity in Settings to count steps"
                        )
                        openAppSettings()
                    } else {
                        viewModel.showToast(
                            if (isZh) "未授予健身运动权限，无法读取手机步数"
                            else "Physical Activity permission denied"
                        )
                    }
                }
            }

            // Health Connect 权限申请（未安装 Health Connect 时安全降级到手机计步器）
            val healthLauncher = rememberLauncherForActivityResult(
                PermissionController.createRequestPermissionResultContract()
            ) {
                viewModel.refreshHealthAndSampleSteps()
            }

            // SAF 导出 JSON 备份文件
            val exportLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.CreateDocument("application/json")
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        val content = viewModel.exportBackupJson()
                        contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(content.toByteArray(Charsets.UTF_8))
                        }
                        viewModel.showToast(if (isZh) "备份已导出" else "Backup exported")
                    }.onFailure {
                        viewModel.showToast(if (isZh) "导出失败：${it.message}" else "Export failed")
                    }
                }
            }

            // SAF 导入 iOS / 安卓 JSON 备份文件
            val importLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    runCatching {
                        val raw = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                            ?.toString(Charsets.UTF_8) ?: ""
                        viewModel.importBackupJson(raw) { res ->
                            res.onSuccess { (wCount, wtCount) ->
                                viewModel.showToast(
                                    if (isZh) "导入成功：+$wCount 条训练，+$wtCount 条体重"
                                    else "Imported $wCount workouts, $wtCount weights"
                                )
                            }.onFailure { err ->
                                viewModel.showToast(if (isZh) "导入失败：${err.message}" else "Import failed")
                            }
                        }
                    }
                }
            }

            fun handleTapHealthData() {
                val repo = viewModel.healthRepo
                // 1. 若手机支持硬件计步且尚未授予健身运动权限，优先拉起系统授权（兼容所有国行手机）
                if (repo.isStepSensorSupported() && !repo.isActivityRecognitionGranted() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    activityRecognitionLauncher.launch(Manifest.permission.ACTIVITY_RECOGNITION)
                    return
                }
                // 2. 若本机安装了 Health Connect 且尚未连接，引导授权 Health Connect
                if (repo.isSdkAvailable() && state.health.state != HealthConnectionState.CONNECTED) {
                    runCatching { healthLauncher.launch(repo.requiredPermissions) }
                        .onFailure { viewModel.refreshHealthAndSampleSteps() }
                    return
                }
                // 3. 已启用手机计步或 Health Connect 时刷新一次步数采样
                if (state.health.state == HealthConnectionState.PHONE_SENSOR) {
                    viewModel.refreshHealthAndSampleSteps()
                    viewModel.showToast(if (isZh) "手机计步已刷新" else "Phone steps refreshed")
                } else if (state.health.state == HealthConnectionState.CONNECTED) {
                    viewModel.refreshHealthAndSampleSteps()
                    viewModel.showToast(if (isZh) "Health Connect 数据已刷新" else "Health Connect refreshed")
                } else {
                    viewModel.showToast(
                        if (isZh) "本机不支持计步传感器，睡眠和静息心率可手动记录"
                        else "No step sensor on device; sleep & RHR can be logged manually"
                    )
                }
            }

            XTrainingTheme(
                appearance = state.settings.appearance,
                skin = state.settings.skin
            ) {
                RootScreen(
                    state = state,
                    chosenParts = viewModel.resolvedChosenParts(state),
                    onTogglePart = viewModel::togglePickedPart,
                    onSelectCycleDay = viewModel::selectCycleStepAsToday,
                    onToggleRest = viewModel::toggleTodayRest,
                    onFinishToday = { viewModel.setTodayDone(true) },
                    onOpenNewOrTodayLogSheet = { viewModel.openNewOrTodayWorkoutSheet() },
                    onEditWorkout = viewModel::openExistingWorkoutSheet,
                    onDismissLogSheet = viewModel::dismissLogSheet,
                    onSaveAndCloseLogSheet = viewModel::saveAndCloseLogSheet,
                    onDeleteWorkout = viewModel::deleteWorkout,
                    onClearRestoredDraft = viewModel::clearRestoredDraft,
                    onUpdateDraft = viewModel::updateDraft,
                    onSetExerciseUnit = viewModel::setExerciseUnit,
                    onSetPlateConfig = viewModel::setPlateConfig,
                    onSetExerciseTarget = viewModel::setExerciseTarget,
                    onTriggerAutoRest = viewModel::triggerAutoRestIfEligible,
                    onStartRest = { sec, ex ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.startRest(sec, ex)
                    },
                    onSelectRestPreset = viewModel::selectRestPresetOnly,
                    onAdjustRest = viewModel::adjustRest,
                    onStopRest = viewModel::stopRest,
                    onLogWeightKg = viewModel::logWeightKg,
                    onDeleteWeight = viewModel::deleteWeight,
                    onAddMealEntry = { name, per, grams, meal, foodId, source, unitLbl ->
                        viewModel.addMealEntry(name, per, grams, meal, foodId, source, Day.today, unitLbl)
                    },
                    onDeleteMealEntry = viewModel::deleteMealEntry,
                    onSaveFood = viewModel::saveFoodItem,
                    onUpdateDietGoal = viewModel::updateDietGoal,
                    onLookupBarcode = viewModel::lookupBarcode,
                    onSaveSupplement = viewModel::saveSupplement,
                    onDeleteSupplement = viewModel::deleteSupplement,
                    onToggleSupplement = viewModel::toggleSupplementTaken,
                    onToggleFollowRace = viewModel::toggleFollowRace,
                    onRefreshLive = viewModel::refreshLiveStatus,
                    onRefreshDouyinRank = viewModel::refreshDouyinRank,
                    onUpdateNickname = viewModel::updateNickname,
                    onSetGlobalLb = viewModel::setGlobalLb,
                    onSetPerExerciseUnit = viewModel::setPerExerciseUnit,
                    onSetAppearance = viewModel::setAppearance,
                    onSetSkin = viewModel::setSkin,
                    onSetCycle = viewModel::setCycle,
                    onSetAutoRest = viewModel::setAutoRest,
                    onSetReminder = { enabled, hour, min ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.setReminder(enabled, hour, min)
                    },
                    onTapHealthData = ::handleTapHealthData,
                    onSaveManualSleep = viewModel::saveManualSleep,
                    onDeleteManualSleep = viewModel::deleteManualSleep,
                    onSaveManualRhr = { bpm -> viewModel.saveManualRhr(bpm) },
                    onMarkXiaomiStepTipShown = viewModel::markXiaomiStepTipShown,
                    onOpenAppSettings = ::openAppSettings,
                    onExportBackupFile = {
                        exportLauncher.launch("xtraining-backup-${Day.today}.json")
                    },
                    onImportBackupFile = {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    },
                    onPasteBackupJson = { raw ->
                        viewModel.importBackupJson(raw) { res ->
                            res.onSuccess { (wCount, wtCount) ->
                                viewModel.showToast(
                                    if (isZh) "导入成功：+$wCount 条训练，+$wtCount 条体重"
                                    else "Imported $wCount workouts, $wtCount weights"
                                )
                            }.onFailure {
                                viewModel.showToast(if (isZh) "备份内容格式无效" else "Invalid backup JSON")
                            }
                        }
                    },
                    onClearData = viewModel::clearSelectedData,
                    onRestoreClearedData = viewModel::restoreClearedData,
                    onClearToast = viewModel::clearToast
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshHealthAndSampleSteps()
    }

    override fun onStop() {
        super.onStop()
        // C1: App 切后台立即原子保存未完成草稿，防止被系统杀进程丢失
        viewModel.flushDraftImmediately()
    }

    private fun openAppSettings() {
        runCatching {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", packageName, null)
                }
            )
        }
    }
}
