package com.kaigreen.xtraining

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.health.connect.client.PermissionController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.kaigreen.xtraining.data.HabitKind
import com.kaigreen.xtraining.data.HealthConnectionState
import com.kaigreen.xtraining.data.globe.GymStore
import com.kaigreen.xtraining.model.Day
import com.kaigreen.xtraining.ui.RootScreen
import com.kaigreen.xtraining.ui.XTrainingViewModel
import com.kaigreen.xtraining.ui.theme.XTrainingTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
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

            // 打卡地球：粗略定位权限（仅首次打开选健身房或点「允许定位」时申请，不接第三方地图 SDK）
            var askedCoarseOnce by remember { mutableStateOf(false) }
            val coarseLocationLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                askedCoarseOnce = true
                viewModel.onLocationPermissionResult(granted)
                if (!granted) {
                    val canAskAgain = ActivityCompat.shouldShowRequestPermissionRationale(
                        this,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                    if (!canAskAgain && state.gymState.locDenied) {
                        viewModel.showToast(
                            if (isZh) "请在系统设置中开启位置权限以按距离排序或新建健身房"
                            else "Allow Location in Settings to sort nearby gyms or add one"
                        )
                        openAppSettings()
                    }
                }
            }

            // 打卡地球：精确定位权限（仅在点「在当前位置新建」或「纠正位置」时申请）
            var pendingFineLocationCallback by remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
            val fineLocationLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) { result ->
                val fineGranted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                    viewModel.gymStore.hasFineLocationPermission()
                val coarseGranted = fineGranted ||
                    result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
                    viewModel.gymStore.hasCoarseLocationPermission()
                viewModel.onLocationPermissionResult(coarseGranted)
                val cb = pendingFineLocationCallback
                pendingFineLocationCallback = null
                cb?.invoke(fineGranted)
            }

            fun handleRequestFineLocation(onResult: (Boolean) -> Unit) {
                if (viewModel.gymStore.hasFineLocationPermission()) {
                    viewModel.refreshLocationPermissionFlags()
                    onResult(true)
                    return
                }
                pendingFineLocationCallback = onResult
                fineLocationLauncher.launch(
                    arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }

            // 打卡地球：健身房照片（相册 / 全分辨率 FileProvider 拍照，rememberSaveable 防回收丢失，压缩转正去位置信息后上传，用完删临时文件）
            var pendingPhotoGymId by rememberSaveable { mutableStateOf<String?>(null) }
            var pendingCameraPhotoPath by rememberSaveable { mutableStateOf<String?>(null) }
            val pickGymPhotoLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                val gymId = pendingPhotoGymId ?: return@rememberLauncherForActivityResult
                pendingPhotoGymId = null
                if (uri != null) {
                    lifecycleScope.launch {
                        val bytes = withContext(Dispatchers.IO) {
                            GymStore.compressUriToJpeg(applicationContext, uri)
                        }
                        if (bytes == null) {
                            viewModel.showToast(if (isZh) "读取照片失败" else "Failed to read photo")
                            return@launch
                        }
                        val ok = viewModel.uploadGymPhoto(gymId, bytes)
                        viewModel.showToast(
                            if (ok) {
                                if (isZh) "照片已上传，审核通过后展示" else "Uploaded. It will appear after review."
                            } else {
                                if (isZh) "上传失败，请检查网络后重试" else "Upload failed. Please try again."
                            }
                        )
                    }
                }
            }

            val takeGymPhotoLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.TakePicture()
            ) { success ->
                val gymId = pendingPhotoGymId
                val filePath = pendingCameraPhotoPath
                pendingPhotoGymId = null
                pendingCameraPhotoPath = null
                val tempFile = filePath?.let { File(it) }
                if (!success || gymId == null || tempFile == null || !tempFile.exists()) {
                    runCatching { tempFile?.delete() }
                    return@rememberLauncherForActivityResult
                }
                lifecycleScope.launch {
                    val bytes = withContext(Dispatchers.IO) {
                        try {
                            GymStore.compressFileToJpeg(tempFile)
                        } finally {
                            runCatching { tempFile.delete() }
                        }
                    }
                    if (bytes == null) {
                        viewModel.showToast(if (isZh) "读取照片失败" else "Failed to read photo")
                        return@launch
                    }
                    val ok = viewModel.uploadGymPhoto(gymId, bytes)
                    viewModel.showToast(
                        if (ok) {
                            if (isZh) "照片已上传，审核通过后展示" else "Uploaded. It will appear after review."
                        } else {
                            if (isZh) "上传失败，请检查网络后重试" else "Upload failed. Please try again."
                        }
                    )
                }
            }

            fun launchCameraForGym(gymId: String) {
                runCatching {
                    val dir = File(cacheDir, "gym_photos").apply { mkdirs() }
                    val photoFile = File(dir, "gym_cam_${System.currentTimeMillis()}.jpg")
                    val contentUri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", photoFile)
                    pendingPhotoGymId = gymId
                    pendingCameraPhotoPath = photoFile.absolutePath
                    takeGymPhotoLauncher.launch(contentUri)
                }.onFailure {
                    pendingCameraPhotoPath?.let { p -> runCatching { File(p).delete() } }
                    pendingPhotoGymId = null
                    pendingCameraPhotoPath = null
                    viewModel.showToast(if (isZh) "无法打开相机" else "Unable to open camera")
                }
            }

            val cameraPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                val gymId = pendingPhotoGymId
                if (granted && gymId != null) {
                    launchCameraForGym(gymId)
                } else {
                    pendingPhotoGymId = null
                    viewModel.showToast(if (isZh) "需要相机权限才能拍照" else "Camera permission required")
                }
            }

            fun handleRequestCoarseLocation() {
                if (viewModel.gymStore.hasCoarseLocationPermission()) {
                    viewModel.locateIfGranted()
                    return
                }
                val canAsk = ActivityCompat.shouldShowRequestPermissionRationale(
                    this,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
                if (askedCoarseOnce && !canAsk) {
                    viewModel.showToast(
                        if (isZh) "请在系统设置中允许位置权限" else "Please enable Location permission in Settings"
                    )
                    openAppSettings()
                } else {
                    coarseLocationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            }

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

            fun handleRequestExtraHabitHcPermission(kind: HabitKind) {
                val repo = viewModel.healthRepo
                if (!repo.isSdkAvailable()) return
                val perm = repo.permissionForHabit(kind)
                if (perm.isNotEmpty()) {
                    runCatching { healthLauncher.launch(perm) }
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
                    onStartWorkoutFromPlan = viewModel::startWorkoutFromPlan,
                    onStartCardioSession = { sport, mode, goalMin, interval ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.startCardioSession(sport, mode, goalMin, interval)
                    },
                    onToggleCardioPause = viewModel::toggleCardioPause,
                    onFinishCardioAndSave = viewModel::finishCardioAndSave,
                    onDiscardCardioSession = viewModel::discardCardioSession,
                    onManualSaveCardio = viewModel::logManualCardio,
                    onEditWorkout = viewModel::openExistingWorkoutSheet,
                    onDismissLogSheet = viewModel::dismissLogSheet,
                    onSaveAndCloseLogSheet = viewModel::saveAndCloseLogSheet,
                    onDeleteWorkout = viewModel::deleteWorkout,
                    onClearRestoredDraft = viewModel::clearDraftWithUndo,
                    onUpdateDraft = viewModel::updateDraft,
                    onToggleSetDone = { exId, setId, focused ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.toggleSetDone(exId, setId, focused)
                    },
                    onDeleteSetWithUndo = viewModel::deleteSetWithUndo,
                    onDeleteExerciseWithUndo = viewModel::deleteExerciseWithUndo,
                    onDismissLogUndo = viewModel::dismissLogUndo,
                    onConsumeScrollToExercise = viewModel::consumeScrollToExercise,
                    onSetCustomPart = viewModel::setCustomPart,
                    onStartTimedRun = { exId, setId, exName, targetSec ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        viewModel.startTimedRun(exId, setId, exName, targetSec)
                    },
                    onResetTimedRun = viewModel::resetTimedRun,
                    onStopTimedRun = viewModel::stopTimedRunAndSave,
                    onSetTimedExercise = viewModel::setTimedExercise,
                    onOpenReadOnlySummary = viewModel::openReadOnlySummary,
                    onOpenExerciseInLog = viewModel::openLogSheetScrolledToExercise,
                    onAddWater = { ml -> viewModel.logWaterWithUndo(ml) },
                    onCheckSupplementFromHome = { supp -> viewModel.takeSupplementFromHomeWithUndo(supp) },
                    onDismissHomeUndo = viewModel::dismissHomeUndo,
                    onSaveHomeLayout = viewModel::setHomeLayout,
                    onSaveMood = viewModel::setMood,
                    onSaveHabitLayout = viewModel::setHabitLayout,
                    onRequestExtraHabitHcPermission = ::handleRequestExtraHabitHcPermission,
                    onReturnFromSummaryToEdit = viewModel::returnFromSummaryToEdit,
                    onUpdateSummaryMood = viewModel::updatePendingSummaryMood,
                    onUpdateSummaryNote = viewModel::updatePendingSummaryNote,
                    onConfirmSummary = viewModel::confirmPendingSummary,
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
                    onDeleteFood = viewModel::deleteFoodItem,
                    onUpdateDietGoal = viewModel::updateDietGoal,
                    onLookupBarcode = viewModel::lookupBarcode,
                    onSaveSupplement = viewModel::saveSupplement,
                    onDeleteSupplement = viewModel::deleteSupplement,
                    onToggleSupplement = viewModel::toggleSupplementTaken,
                    onDismissDietUndo = viewModel::dismissDietUndo,
                    onDismissProgressUndo = viewModel::dismissProgressUndo,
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
                    onSetRestVibrate = viewModel::setRestVibrate,
                    onSetRestVoiceMode = viewModel::setRestVoiceMode,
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
                    onClearToast = viewModel::clearToast,
                    onShowToast = viewModel::showToast,
                    onOpenLogSheetWithGym = viewModel::openLogSheetWithGym,
                    onRefreshGlobe = viewModel::refreshGlobe,
                    onMarkGlobeSeen = viewModel::markGlobeSeen,
                    onClearGlobeBadKeyError = viewModel::clearGlobeBadKeyError,
                    onSetGlobePublic = viewModel::setGlobePublic,
                    onSetGlobeShareOption = viewModel::setGlobeShareOption,
                    onAgreeCommunityGuidelines = viewModel::agreeCommunityGuidelines,
                    onSetLifterChar = viewModel::setLifterChar,
                    onRequestLocationPermission = ::handleRequestCoarseLocation,
                    onRequestFineLocationPermission = ::handleRequestFineLocation,
                    onFetchFreshPreciseLocation = viewModel::fetchFreshPreciseLocation,
                    onReverseGeocodeCity = viewModel::reverseGeocodeCity,
                    onRequestPickGymPhotoGallery = { gymId ->
                        pendingPhotoGymId = gymId
                        pickGymPhotoLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onRequestTakeGymPhotoCamera = { gymId ->
                        val hasCam = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        if (hasCam) {
                            launchCameraForGym(gymId)
                        } else {
                            pendingPhotoGymId = gymId
                            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    },
                    onFixGymLocation = viewModel::fixGymLocation,
                    onSubmitUgcReport = viewModel::reportUgcTarget,
                    onBlockUgcUser = viewModel::blockUgcUser,
                    onUnblockUgcUser = viewModel::unblockUgcUser,
                    onDeleteMyGlobeData = viewModel::deleteMyGlobeData,
                    onFetchUserToday = viewModel::fetchUserToday
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshActiveDraftFromDisk()
        viewModel.refreshHealthAndSampleSteps()
        // 切回前台时自动刷新打卡地球（5 分钟节流）并补传离线打卡队列
        viewModel.refreshGlobe(force = false)
        viewModel.refreshLocationPermissionFlags()
        if (viewModel.gymStore.hasCoarseLocationPermission()) {
            viewModel.locateIfGranted()
        }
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
