package vn.langfocus.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Newspaper
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.WorkOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import vn.langfocus.model.Config
import vn.langfocus.model.LangError
import vn.langfocus.model.Store

// ------------------------------------------------------------------ actions

/** Runs a config change, shows refusals as a snackbar and asks for VPN consent if needed. */
class Actions(
    private val ctx: Context,
    private val snackbar: SnackbarHostState,
    private val scope: CoroutineScope,
    val requestVpn: () -> Unit,
) {
    fun toast(text: String) {
        scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(text) }
    }

    fun run(ok: String? = null, change: (Config) -> Config): Boolean = try {
        Store.update(ctx, change)
        if (Store.status.value.needsConsent) requestVpn()
        ok?.let(::toast)
        true
    } catch (e: LangError) {
        toast(e.message ?: "Không thực hiện được")
        false
    }
}

val LocalActions = staticCompositionLocalOf<Actions> { error("Actions not provided") }

/** Current time in seconds, ticking every second. */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            now = System.currentTimeMillis() / 1000
        }
    }
    return now
}

// ------------------------------------------------------------------- apps

data class AppEntry(val pkg: String, val label: String)

/** Launchable apps on the device and their icons. */
object Apps {
    private val icons = LruCache<String, ImageBitmap>(200)
    private var cache: List<AppEntry>? = null

    fun launchable(ctx: Context, refresh: Boolean = false): List<AppEntry> {
        if (!refresh) cache?.let { return it }
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { AppEntry(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { it.pkg != ctx.packageName }
            .distinctBy { it.pkg }
            .sortedBy { it.label.lowercase() }
            .also { cache = it }
    }

    fun label(ctx: Context, pkg: String): String? = try {
        val pm = ctx.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        null
    }

    fun icon(ctx: Context, pkg: String): ImageBitmap? = icons.get(pkg) ?: try {
        ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap().also { icons.put(pkg, it) }
    } catch (_: Exception) {
        null
    }
}

@Composable
fun AppIcon(pkg: String, size: Dp = 32.dp) {
    val ctx = LocalContext.current
    val bmp = remember(pkg) { Apps.icon(ctx, pkg) }
    if (bmp != null) Image(bmp, null, Modifier.size(size).clip(RoundedCornerShape(size / 4.5f)))
    else Box(Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(C.panel2))
}

// ------------------------------------------------------------- group icons

val GROUP_ICONS: List<Pair<String, ImageVector>> = listOf(
    "users" to Icons.Outlined.People,
    "messages" to Icons.Outlined.Forum,
    "video" to Icons.Outlined.Videocam,
    "tv" to Icons.Outlined.Tv,
    "newspaper" to Icons.Outlined.Newspaper,
    "cart" to Icons.Outlined.ShoppingCart,
    "gamepad" to Icons.Outlined.SportsEsports,
    "music" to Icons.Outlined.MusicNote,
    "camera" to Icons.Outlined.PhotoCamera,
    "wallet" to Icons.Outlined.AccountBalanceWallet,
    "trophy" to Icons.Outlined.EmojiEvents,
    "heart" to Icons.Outlined.FavoriteBorder,
    "book" to Icons.AutoMirrored.Outlined.MenuBook,
    "briefcase" to Icons.Outlined.WorkOutline,
    "globe" to Icons.Outlined.Public,
    "shield" to Icons.Outlined.Block,
)

fun groupIcon(key: String): ImageVector = GROUP_ICONS.firstOrNull { it.first == key }?.second ?: Icons.Outlined.Block

@Composable
fun IconTile(icon: ImageVector, size: Dp = 32.dp, tint: Color = C.text2) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(8.dp)).background(C.panel2).border(1.dp, C.border, RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(size * 0.55f), tint = tint) }
}

// -------------------------------------------------------------- primitives

@Composable
fun Panel(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(16.dp), content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(C.panel)
            .border(1.dp, C.border, RoundedCornerShape(12.dp))
            .padding(padding),
        content = content,
    )
}

@Composable
fun ScreenHeader(title: String, subtitle: String? = null, action: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = C.text)
            if (subtitle != null) Text(subtitle, color = C.text2, fontSize = 13.5.sp, modifier = Modifier.padding(top = 4.dp))
        }
        action?.invoke()
    }
}

@Composable
fun Label(text: String, modifier: Modifier = Modifier, trailing: String? = null) {
    Row(modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(text, color = C.text2, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        if (trailing != null) Text(trailing, color = C.text3, fontSize = 12.5.sp)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = C.accent, onClick: () -> Unit) {
    Button(
        onClick, modifier.height(48.dp), enabled = enabled, shape = RoundedCornerShape(10.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.White),
    ) { Text(text, fontWeight = FontWeight.SemiBold, fontSize = 15.sp) }
}

@Composable
fun SecondaryButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentColor: Color = C.text,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick, modifier.height(44.dp), enabled = enabled, shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, C.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = C.panel2, contentColor = contentColor),
        contentPadding = PaddingValues(horizontal = 14.dp),
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(17.dp)); Spacer(Modifier.width(8.dp))
        }
        Text(text, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun LangSwitch(on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Switch(
        on, onChange, enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedTrackColor = C.accent, checkedThumbColor = Color.White,
            uncheckedTrackColor = C.borderStrong, uncheckedThumbColor = Color.White, uncheckedBorderColor = Color.Transparent,
        ),
    )
}

@Composable
fun CheckMark(checked: Boolean) {
    Box(
        Modifier.size(20.dp).clip(RoundedCornerShape(5.dp))
            .background(if (checked) C.accent else C.bg)
            .border(1.dp, if (checked) C.accent else C.borderStrong, RoundedCornerShape(5.dp)),
        contentAlignment = Alignment.Center,
    ) { if (checked) Icon(Icons.Outlined.Check, null, Modifier.size(14.dp), tint = Color.White) }
}

/** A bordered list where every row is separated by a hairline. */
@Composable
fun RowList(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, C.border, RoundedCornerShape(10.dp)),
        content = content,
    )
}

@Composable
fun ListRow(onClick: (() -> Unit)? = null, first: Boolean = false, content: @Composable RowScope.() -> Unit) {
    if (!first) Box(Modifier.fillMaxWidth().height(1.dp).background(C.border))
    Row(
        Modifier.fillMaxWidth().let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
fun Badge(text: String, color: Color, background: Color, icon: ImageVector? = null) {
    Row(
        Modifier.clip(CircleShape).background(background).padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(12.dp), tint = color); Spacer(Modifier.width(4.dp))
        }
        Text(text, color = color, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun Dot(color: Color) = Box(Modifier.size(8.dp).clip(CircleShape).background(color))

/** Countdown ring: a single solid stroke, no gradient. */
@Composable
fun Ring(progress: Float, color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(C.border, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            if (progress > 0f) {
                drawArc(color, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
        content()
    }
}

// ------------------------------------------------------------- site icons

/** Site favicons via DuckDuckGo's icon service, cached in memory and on disk. */
object SiteIcons {
    private val mem = LruCache<String, ImageBitmap>(100)

    fun load(ctx: Context, domain: String): ImageBitmap? {
        mem.get(domain)?.let { return it }
        val file = java.io.File(ctx.cacheDir, "icons/$domain.ico")
        val bytes = if (file.exists()) file.readBytes() else try {
            val conn = java.net.URL("https://icons.duckduckgo.com/ip3/$domain.ico").openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 8000; conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "lang-focus")
            if (conn.responseCode != 200) null else conn.inputStream.use { it.readBytes() }.also {
                file.parentFile?.mkdirs(); file.writeBytes(it)
            }
        } catch (_: Exception) {
            null
        } ?: return null
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()?.also { mem.put(domain, it) }
    }
}

@Composable
fun SiteIcon(domain: String, size: Dp = 28.dp) {
    val ctx = LocalContext.current
    val bmp by androidx.compose.runtime.produceState<ImageBitmap?>(null, domain) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { SiteIcons.load(ctx, domain) }
    }
    val b = bmp
    if (b != null) {
        Image(b, null, Modifier.size(size).clip(RoundedCornerShape(6.dp)))
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(6.dp)).background(C.panel2).border(1.dp, C.border, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) { Text(domain.take(1).uppercase(), color = C.text2, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
    }
}
