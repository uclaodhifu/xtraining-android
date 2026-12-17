package com.kaigreen.xtraining.ui.globe

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaigreen.xtraining.model.ReportReason
import com.kaigreen.xtraining.model.UgcReportTarget
import com.kaigreen.xtraining.ui.theme.*
import kotlinx.coroutines.launch

object GlobeLegalLinks {
    fun privacyUrl(isChinese: Boolean): String =
        if (isChinese) "https://xtraining-events.vercel.app/privacy-zh.html"
        else "https://xtraining-events.vercel.app/privacy.html"

    fun supportUrl(isChinese: Boolean): String =
        if (isChinese) "https://xtraining-events.vercel.app/support-zh.html"
        else "https://xtraining-events.vercel.app/support.html"
}

/**
 * 社区规则确认面板（对齐 iOS CommunityGuidelinesSheet）
 * 首次开启公开打卡或上传健身房照片前弹出，同意后方可公开内容
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityGuidelinesBottomSheet(
    onAgree: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        CommunityGuidelinesSheetContent(
            onAgree = onAgree,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun CommunityGuidelinesSheetContent(
    onAgree: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val context = LocalContext.current
    val view = LocalView.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(cs.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shield,
                    contentDescription = null,
                    tint = cs.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column {
                Text(
                    text = if (isZh) "社区规则" else "Community Guidelines",
                    color = cs.onSurface,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isZh) "打卡地球公开内容" else "Public content on Gym Globe",
                    color = cs.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        }

        GlassCard(cornerRadius = 20.dp, padding = 16.dp) {
            Text(
                text = if (isZh) {
                    "你在打卡地球上公开的昵称、照片和健身房信息对所有用户可见。请勿发布色情低俗、暴力、骚扰辱骂、垃圾广告或侵权内容。违规内容将被移除，相关账号可能被限制使用。你可以随时举报或屏蔽任何用户。"
                } else {
                    "Your nickname, photos, and gym details on Gym Globe are visible to everyone. Explicit, violent, harassing, spam, or copyright-infringing content is not allowed. Violating content will be removed and accounts suspended. You can report or block any user at any time."
                },
                color = cs.onSurface,
                fontSize = 15.sp,
                lineHeight = 22.sp
            )
        }

        TextButton(
            onClick = {
                Haptics.tap(view)
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(GlobeLegalLinks.privacyUrl(isZh)))
                    context.startActivity(intent)
                }
            },
            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 4.dp)
        ) {
            Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (isZh) "查看隐私政策" else "View Privacy Policy",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentCapsuleButton(
                text = if (isZh) "同意并继续" else "Agree & Continue",
                onClick = {
                    Haptics.success(view)
                    onAgree()
                },
                modifier = Modifier.fillMaxWidth()
            )
            TextButton(
                onClick = {
                    Haptics.tap(view)
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isZh) "取消" else "Cancel",
                    color = cs.onSurfaceVariant,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

/**
 * 举报底部面板（对齐 iOS ReportSheet）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportBottomSheet(
    target: UgcReportTarget,
    onSubmitReport: suspend (UgcReportTarget, ReportReason) -> Boolean,
    onReportedSuccess: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        ReportSheetContent(
            target = target,
            onSubmitReport = onSubmitReport,
            onReportedSuccess = onReportedSuccess,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun ReportSheetContent(
    target: UgcReportTarget,
    onSubmitReport: suspend (UgcReportTarget, ReportReason) -> Boolean,
    onReportedSuccess: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()

    var selected by remember { mutableStateOf(ReportReason.PORN) }
    var sending by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "举报" else "Report",
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onDismiss) {
                Text(if (isZh) "取消" else "Cancel")
            }
        }

        GlassCard(cornerRadius = 20.dp, padding = 14.dp) {
            Text(
                text = if (isZh) "举报对象" else "Reporting",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = target.label,
                color = cs.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        GlassCard(cornerRadius = 24.dp, padding = 14.dp) {
            Text(
                text = if (isZh) "举报原因" else "Reason",
                color = cs.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Spacer(Modifier.height(8.dp))
            ReportReason.entries.forEachIndexed { idx, reason ->
                if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 8.dp))
                val checked = selected == reason
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            Haptics.tap(view)
                            selected = reason
                        }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = reason.title(isZh),
                        color = cs.onSurface,
                        fontSize = 15.sp,
                        fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Icon(
                        imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (checked) cs.primary else cs.outline,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        if (failed) {
            Text(
                text = if (isZh) "提交失败，请检查网络后重试。" else "Submission failed. Please check your connection and try again.",
                color = cs.error,
                fontSize = 13.sp
            )
        }

        AccentCapsuleButton(
            text = if (sending) (if (isZh) "提交中..." else "Submitting...") else (if (isZh) "提交举报" else "Submit Report"),
            enabled = !sending,
            onClick = {
                scope.launch {
                    sending = true
                    failed = false
                    val ok = onSubmitReport(target, selected)
                    sending = false
                    if (ok) {
                        Haptics.success(view)
                        onDismiss()
                        onReportedSuccess(
                            if (isZh) "已收到举报，我们会在 24 小时内处理"
                            else "Report received. We will review it within 24 hours."
                        )
                    } else {
                        failed = true
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 训练公开档位设置面板（对齐 iOS TrainingShareView）
 * 0=不公开，1=只公开部位，2=公开动作，3=公开动作和重量
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrainingShareBottomSheet(
    isPublic: Boolean,
    shareLevel: Int,
    onSelectOption: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        TrainingShareSheetContent(
            isPublic = isPublic,
            shareLevel = shareLevel,
            onSelectOption = onSelectOption,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun TrainingShareSheetContent(
    isPublic: Boolean,
    shareLevel: Int,
    onSelectOption: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val current = if (isPublic) shareLevel.coerceIn(1, 3) else 0

    val options = remember(isZh) {
        listOf(
            Triple(
                0,
                if (isZh) "不公开" else "Private",
                if (isZh) "不出现在打卡地球上，其他人看不到你的训练" else "Hidden on Gym Globe; others won't see your workouts"
            ),
            Triple(
                1,
                if (isZh) "只公开部位" else "Muscles Only",
                if (isZh) "只显示今天练了哪些部位，如 胸 / 肩 / 手臂" else "Tags like Chest / Shoulders / Arms"
            ),
            Triple(
                2,
                if (isZh) "公开动作" else "Share Exercises",
                if (isZh) "显示部位，以及今天练的动作和完成组数" else "Muscles plus today's exercises and progress"
            ),
            Triple(
                3,
                if (isZh) "公开动作和重量" else "Exercises & Weights",
                if (isZh) "同时显示每个动作最重一组的重量与次数" else "Also includes top weight, reps, and sets"
            )
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "训练公开档位" else "Workout Sharing",
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onDismiss) {
                Text(if (isZh) "完成" else "Done")
            }
        }

        Text(
            text = if (isZh) "别人在打卡地球上点你的小人时，能看到什么" else "What others see when they tap your avatar on Gym Globe",
            color = cs.onSurfaceVariant,
            fontSize = 13.sp
        )

        GlassCard(cornerRadius = 24.dp, padding = 14.dp) {
            options.forEachIndexed { idx, (code, title, desc) ->
                if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
                val checked = current == code
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            Haptics.tap(view)
                            onSelectOption(code)
                        }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = title,
                            color = cs.onSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = desc,
                            color = cs.onSurfaceVariant,
                            fontSize = 12.sp
                        )
                    }
                    Icon(
                        imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (checked) cs.primary else cs.outline,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
            val bullets = if (isZh) {
                listOf(
                    "• 身体体重从不上传。",
                    "• 只公开当天的训练内容，隔天自动隐藏。",
                    "• 切换档位后立即生效，并同步更新今天已公开的内容。",
                    "• 每次选健身房时也可以单独开关「公开到打卡地球」。"
                )
            } else {
                listOf(
                    "• Body weight is never uploaded.",
                    "• Only today's workout is shared and hides automatically the next day.",
                    "• Changes take effect immediately and update anything already shared.",
                    "• Toggle \"Public on Globe\" when picking a gym per workout."
                )
            }
            bullets.forEach { line ->
                Text(text = line, color = cs.onSurfaceVariant, fontSize = 12.sp, lineHeight = 17.sp)
            }
        }
    }
}

/**
 * 已屏蔽的用户管理面板（对齐 iOS BlockedUsersView）
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BlockedUsersBottomSheet(
    blockedUids: Set<String>,
    blockedNames: Map<String, String>,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = cs.surfaceContainerLow
    ) {
        BlockedUsersSheetContent(
            blockedUids = blockedUids,
            blockedNames = blockedNames,
            onUnblock = onUnblock,
            onDismiss = onDismiss
        )
    }
}

@Composable
fun BlockedUsersSheetContent(
    blockedUids: Set<String>,
    blockedNames: Map<String, String>,
    onUnblock: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isZh = LocalIsChinese.current
    val view = LocalView.current
    val rows = remember(blockedUids, blockedNames, isZh) {
        blockedUids.sorted().map { uid ->
            uid to (blockedNames[uid]?.takeIf { it.isNotBlank() } ?: if (isZh) "已屏蔽用户" else "Blocked User")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isZh) "已屏蔽的人" else "Blocked Users",
                color = cs.onSurface,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
            TextButton(onClick = onDismiss) {
                Text(if (isZh) "完成" else "Done")
            }
        }

        if (rows.isEmpty()) {
            GlassCard(cornerRadius = 24.dp, padding = 24.dp, modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Block, contentDescription = null, tint = cs.onSurfaceVariant, modifier = Modifier.size(30.dp))
                    Text(
                        text = if (isZh) "暂无已屏蔽的用户" else "No blocked users",
                        color = cs.onSurfaceVariant,
                        fontSize = 14.sp
                    )
                }
            }
        } else {
            GlassCard(cornerRadius = 24.dp, padding = 14.dp) {
                rows.forEachIndexed { idx, (uid, nick) ->
                    if (idx > 0) GlassDivider(modifier = Modifier.padding(vertical = 10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = nick,
                                color = cs.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = uid.take(12),
                                color = cs.onSurfaceVariant,
                                fontSize = 12.sp
                            )
                        }
                        FilledTonalButton(
                            onClick = {
                                Haptics.tap(view)
                                onUnblock(uid)
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text(if (isZh) "取消屏蔽" else "Unblock", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

fun shareOptionSummary(isPublic: Boolean, shareLevel: Int, isChinese: Boolean): String =
    when (if (isPublic) shareLevel.coerceIn(1, 3) else 0) {
        0 -> if (isChinese) "不公开" else "Private"
        1 -> if (isChinese) "只公开部位" else "Muscles Only"
        2 -> if (isChinese) "公开动作" else "Exercises"
        else -> if (isChinese) "动作和重量" else "Weights"
    }
