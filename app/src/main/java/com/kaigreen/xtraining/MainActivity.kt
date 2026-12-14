package com.kaigreen.xtraining

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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

            // Health Connect 权限申请（未安装 Health Connect 时安全降级，不崩溃）
            val healthLauncher = rememberLauncherForActivityResult(
                PermissionController.createRequestPermissionResultContract()
            ) {
                viewModel.refreshHealth()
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
                    onPrepareDraft = { viewModel.prepareDraftForToday() },
                    onEditWorkout = viewModel::editWorkout,
                    onUpdateDraft = viewModel::updateDraft,
                    onSaveDraft = viewModel::saveDraft,
                    onSetExerciseUnit = viewModel::setExerciseUnit,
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
                    onConnectHealth = {
                        if (viewModel.healthRepo.isSdkAvailable()) {
                            runCatching { healthLauncher.launch(viewModel.healthRepo.requiredPermissions) }
                                .onFailure { viewModel.showToast(if (isZh) "无法打开 Health Connect" else "Health Connect unavailable") }
                        } else {
                            viewModel.showToast(if (isZh) "本机未安装 Health Connect，卡片保持离线显示" else "Health Connect is not installed")
                        }
                    },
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
                    onClearToast = viewModel::clearToast
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshHealth()
    }
}
