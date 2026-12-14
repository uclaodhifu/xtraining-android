package com.kaigreen.xtraining.ui.diet

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.kaigreen.xtraining.data.NutritionOcrParser
import com.kaigreen.xtraining.data.OcrNutritionResult
import com.kaigreen.xtraining.ui.theme.AccentCapsuleButton
import com.kaigreen.xtraining.ui.theme.LocalIsChinese
import com.kaigreen.xtraining.ui.theme.LocalXtPalette
import java.util.concurrent.Executors

/**
 * 离线条码扫描弹窗（CameraX + ML Kit Barcode Scanning）
 * 拒绝相机权限时绝不闪退，可直接手动输入数字条码查询
 */
@OptIn(ExperimentalGetImage::class)
@Composable
fun BarcodeScannerDialog(
    onDismiss: () -> Unit,
    onCodeDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var manualCode by remember { mutableStateOf("") }
    var handled by remember { mutableStateOf(false) }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(28.dp))
                .background(p.card)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isZh) "扫描食品条形码" else "Scan Food Barcode",
                color = p.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )

            if (hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(260.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val executor = Executors.newSingleThreadExecutor()
                            val options = BarcodeScannerOptions.Builder()
                                .setBarcodeFormats(
                                    Barcode.FORMAT_EAN_13,
                                    Barcode.FORMAT_EAN_8,
                                    Barcode.FORMAT_UPC_A,
                                    Barcode.FORMAT_UPC_E,
                                    Barcode.FORMAT_CODE_128
                                )
                                .build()
                            val scanner = BarcodeScanning.getClient(options)
                            val providerFuture = ProcessCameraProvider.getInstance(ctx)
                            providerFuture.addListener({
                                runCatching {
                                    val provider = providerFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    analysis.setAnalyzer(executor) { proxy ->
                                        val mediaImage = proxy.image
                                        if (mediaImage != null && !handled) {
                                            val img = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                                            scanner.process(img)
                                                .addOnSuccessListener { list ->
                                                    val code = list.firstOrNull()?.rawValue?.filter { it.isDigit() }
                                                    if (!handled && !code.isNullOrBlank() && code.length >= 6) {
                                                        handled = true
                                                        onCodeDetected(code)
                                                    }
                                                }
                                                .addOnCompleteListener { proxy.close() }
                                        } else {
                                            proxy.close()
                                        }
                                    }
                                    provider.unbindAll()
                                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        }
                    )
                }
            } else {
                Text(
                    text = if (isZh) "未授予相机权限，可在下方手动输入条码数字查询" else "Camera permission denied. Enter barcode digits below.",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = manualCode,
                    onValueChange = { manualCode = it.filter { ch -> ch.isDigit() } },
                    placeholder = { Text(if (isZh) "手动输入条码（如 690...）" else "Enter barcode digits") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                AccentCapsuleButton(
                    text = if (isZh) "查询" else "Search",
                    height = 48.dp,
                    onClick = {
                        if (manualCode.length >= 6) onCodeDetected(manualCode)
                    }
                )
            }

            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(if (isZh) "取消" else "Cancel", color = p.textSecondary)
            }
        }
    }
}

/**
 * 离线拍营养成分表/配料表弹窗（CameraX + ML Kit Text Recognition 中文版 + GB 28050 解析）
 * 拒绝相机权限时绝不闪退，支持直接粘贴文本测试或手动录入
 */
@OptIn(ExperimentalGetImage::class)
@Composable
fun NutritionLabelScannerDialog(
    onDismiss: () -> Unit,
    onParsed: (OcrNutritionResult) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val p = LocalXtPalette.current
    val isZh = LocalIsChinese.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var latestLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var pasteText by remember { mutableStateOf("") }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPermission = granted
    }
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) launcher.launch(Manifest.permission.CAMERA)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(28.dp))
                .background(p.card)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (isZh) "拍营养成分表（离线中文 OCR）" else "Scan Nutrition Label (Offline OCR)",
                color = p.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            if (hasCameraPermission) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(250.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val executor = Executors.newSingleThreadExecutor()
                            val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
                            val providerFuture = ProcessCameraProvider.getInstance(ctx)
                            providerFuture.addListener({
                                runCatching {
                                    val provider = providerFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    var lastScanMs = 0L
                                    analysis.setAnalyzer(executor) { proxy ->
                                        val now = System.currentTimeMillis()
                                        val mediaImage = proxy.image
                                        if (mediaImage != null && now - lastScanMs > 700L) {
                                            lastScanMs = now
                                            val img = InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees)
                                            recognizer.process(img)
                                                .addOnSuccessListener { visionText ->
                                                    val lines = visionText.textBlocks.flatMap { blk ->
                                                        blk.lines.map { it.text }
                                                    }
                                                    if (lines.isNotEmpty()) latestLines = lines
                                                }
                                                .addOnCompleteListener { proxy.close() }
                                        } else {
                                            proxy.close()
                                        }
                                    }
                                    provider.unbindAll()
                                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                                }
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        }
                    )
                }

                val livePreview = remember(latestLines) {
                    if (latestLines.isEmpty()) null else NutritionOcrParser.parse(latestLines, isZh)
                }
                Text(
                    text = if (livePreview != null && livePreview.recognizedEnergy) {
                        if (isZh) "已识别：${livePreview.per100.kcal.toInt()} kcal / 100g · 蛋白 ${livePreview.per100.protein}g"
                        else "Detected: ${livePreview.per100.kcal.toInt()} kcal/100g · P ${livePreview.per100.protein}g"
                    } else {
                        if (isZh) "对准包装背面营养成分表，识别到数据后点击下方确认" else "Point at the nutrition table and tap Confirm"
                    },
                    color = if (livePreview?.recognizedEnergy == true) p.trendUp else p.textSecondary,
                    fontSize = 13.sp
                )

                AccentCapsuleButton(
                    text = if (isZh) "使用当前识别结果" else "Use Scanned Result",
                    enabled = latestLines.isNotEmpty(),
                    onClick = { onParsed(NutritionOcrParser.parse(latestLines, isZh)) },
                    modifier = Modifier.fillMaxWidth()
                )
            } else {
                Text(
                    text = if (isZh) "未授予相机权限，可直接粘贴营养成分表文字进行离线解析" else "Camera permission denied. Paste label text below.",
                    color = p.textSecondary,
                    fontSize = 13.sp
                )
                OutlinedTextField(
                    value = pasteText,
                    onValueChange = { pasteText = it },
                    placeholder = { Text("每100克\n能量 1580千焦\n蛋白质 24.5克\n脂肪 3.2克\n碳水化合物 60克") },
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                )
                AccentCapsuleButton(
                    text = if (isZh) "离线解析营养成分" else "Parse Label Text",
                    enabled = pasteText.isNotBlank(),
                    onClick = { onParsed(NutritionOcrParser.parse(pasteText.lines(), isZh)) },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) {
                Text(if (isZh) "取消" else "Cancel", color = p.textSecondary)
            }
        }
    }
}
