@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.cycling.feature.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cycling.core.designsystem.apple.AppleTextAction
import com.cycling.core.designsystem.apple.AppleSheet
import com.cycling.core.designsystem.apple.AppleSheetTitle
import com.cycling.core.designsystem.apple.AppleType
import com.cycling.core.designsystem.apple.AppleTheme
import com.cycling.core.designsystem.components.M3SymbolIcon
import com.cycling.core.designsystem.components.SymbolIconName
import com.cycling.core.designsystem.components.HiResBadgeOverlay
import com.cycling.core.designsystem.theme.SonSizes
import com.cycling.core.model.HiResBadge
import com.cycling.core.designsystem.R
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/** 预览列的固定宽度（两张缩略图）：让每一种标的左边缘对齐，标签文字不跟着标牌长短跳动。 */
private val BadgePreviewWidth = SonSizes.thumbnail * 2

@Composable
internal fun hiResBadgeLabel(badge: HiResBadge): String = stringResource(
    when (badge) {
        HiResBadge.OFF -> R.string.settings_hi_res_badge_off
        HiResBadge.HI_RES -> R.string.settings_hi_res_badge_hi_res
        HiResBadge.HI_RES_WIRELESS -> R.string.settings_hi_res_badge_wireless
        HiResBadge.GOLD_SEAL -> R.string.settings_hi_res_badge_gold
        HiResBadge.CUSTOM -> R.string.settings_hi_res_badge_custom
    }
)

/**
 * 小金标选择器。
 *
 * 每一项左边就是它贴在封面上的真实样子 —— 这类纯装饰选项靠文字描述挑不出来。
 */
@Composable
internal fun HiResBadgeDialog(
    current: HiResBadge,
    customUri: String?,
    onSelect: (HiResBadge) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onDismiss: () -> Unit
) {
    AppleSheet(onDismiss = onDismiss) {
        AppleSheetTitle(title = stringResource(R.string.settings_hi_res_badge_dialog_title))
        HiResBadgeOption(
            badge = HiResBadge.OFF,
            labelRes = R.string.settings_hi_res_badge_off,
            selected = current == HiResBadge.OFF,
            customUri = customUri,
            onClick = { onSelect(HiResBadge.OFF) }
        )
        HiResBadgeOption(
            badge = HiResBadge.HI_RES,
            labelRes = R.string.settings_hi_res_badge_hi_res,
            selected = current == HiResBadge.HI_RES,
            customUri = customUri,
            onClick = { onSelect(HiResBadge.HI_RES) }
        )
        HiResBadgeOption(
            badge = HiResBadge.HI_RES_WIRELESS,
            labelRes = R.string.settings_hi_res_badge_wireless,
            selected = current == HiResBadge.HI_RES_WIRELESS,
            customUri = customUri,
            onClick = { onSelect(HiResBadge.HI_RES_WIRELESS) }
        )
        HiResBadgeOption(
            badge = HiResBadge.GOLD_SEAL,
            labelRes = R.string.settings_hi_res_badge_gold,
            selected = current == HiResBadge.GOLD_SEAL,
            customUri = customUri,
            onClick = { onSelect(HiResBadge.GOLD_SEAL) }
        )
        HiResBadgeOption(
            badge = HiResBadge.CUSTOM,
            labelRes = R.string.settings_hi_res_badge_custom,
            selected = current == HiResBadge.CUSTOM,
            customUri = customUri,
            onClick = { onSelect(HiResBadge.CUSTOM) }
        )

        Row(
            modifier = Modifier.padding(start = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AppleTextAction(
                label = stringResource(R.string.settings_hi_res_badge_pick),
                onClick = onPickImage
            )
            if (customUri != null) {
                AppleTextAction(
                    label = stringResource(R.string.settings_hi_res_badge_clear),
                    onClick = onClearImage,
                    tint = AppleTheme.colors.systemRed
                )
            }
        }
    }
}

@Composable
private fun HiResBadgeOption(
    badge: HiResBadge,
    @StringRes labelRes: Int,
    selected: Boolean,
    customUri: String?,
    onClick: () -> Unit
) {
    val colors = AppleTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.width(BadgePreviewWidth),
            contentAlignment = Alignment.CenterStart
        ) {
            if (badge == HiResBadge.OFF) {
                M3SymbolIcon(
                    name = SymbolIconName.Close,
                    filled = false,
                    contentDescription = null,
                    tint = colors.tertiaryLabel
                )
            } else {
                HiResBadgeOverlay(badge = badge, customUri = customUri)
            }
        }
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = stringResource(labelRes),
            style = AppleType.body,
            color = colors.label,
            modifier = Modifier.weight(1f)
        )
        if (selected) {
            M3SymbolIcon(
                name = SymbolIconName.Check,
                filled = true,
                contentDescription = null,
                tint = colors.key,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 小金标图片的私有目录名。放在 files/ 下，随应用卸载一起清掉。 */
private const val HiResBadgeDir = "hi_res_badge"

/**
 * 把用户选的图片拷进应用私有目录，返回 `file://` URI（存的就是它）。
 *
 * 不存 SAF 的 content:// ：那是临时授权，系统随时可以收回，用户重启后只会看到一块空白。
 * 旧图一并删掉，否则换几次就在私有目录里堆几张几 MB 的图。
 */
/**
 * 把小金标图片收进应用私有目录。
 *
 * 不是原样拷贝：这个标在播放页只有 24dp 高，而用户随手挑的可能是 4000px 的 PNG ——
 * 原样存下来等于每次进播放页都去解一张几 MB 的图（Salt 那句「不推荐使用过大的图片文件」
 * 说的就是这件事）。这里按显示尺寸的 4 倍封顶重编码成 PNG，保留透明通道。
 */
internal fun importHiResBadgeImage(context: Context, uri: Uri): String? = runCatching {
    val dir = File(context.filesDir, HiResBadgeDir).apply { mkdirs() }
    val target = File(dir, "badge_${System.currentTimeMillis()}.png")
    val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
    val source = input.use { BitmapFactory.decodeStream(it) } ?: return@runCatching null

    val longest = max(source.width, source.height)
    val scaled = if (longest > BADGE_IMAGE_MAX_PX) {
        val ratio = BADGE_IMAGE_MAX_PX.toFloat() / longest
        Bitmap.createScaledBitmap(
            source,
            max((source.width * ratio).roundToInt(), 1),
            max((source.height * ratio).roundToInt(), 1),
            true
        )
    } else {
        source
    }
    target.outputStream().use { sink ->
        scaled.compress(Bitmap.CompressFormat.PNG, 100, sink)
    }
    if (scaled !== source) scaled.recycle()
    source.recycle()

    dir.listFiles()?.forEach { if (it != target) it.delete() }
    Uri.fromFile(target).toString()
}.getOrNull()

/** 小金标图片的最长边上限（像素）。24dp 的标在 3x 屏上也只有 72px，320 已经很奢侈了。 */
private const val BADGE_IMAGE_MAX_PX = 320

/** 删除小金标图片；只认自己目录下的路径，避免一条脏数据把别处的文件删掉。 */
internal fun deleteHiResBadgeImage(context: Context, uriString: String?) {
    val path = uriString?.let { Uri.parse(it).path } ?: return
    if (!path.startsWith(File(context.filesDir, HiResBadgeDir).path)) return
    runCatching { File(path).delete() }
}
