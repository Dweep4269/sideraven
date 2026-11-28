/* This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at http://mozilla.org/MPL/2.0/. */

package pt.dweep.sideraven.ui

import android.app.Dialog
import android.content.ActivityNotFoundException
import android.content.DialogInterface
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.ViewCompat
import com.google.android.material.R as materialR
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import mozilla.components.support.ktx.android.view.setNavigationBarColorCompat
import mozilla.components.support.utils.ext.top
import org.mozilla.fenix.R
import org.mozilla.fenix.theme.FirefoxTheme
import pt.dweep.sideraven.ChangelogBlock
import pt.dweep.sideraven.SideravenUpdateRepository
import pt.dweep.sideraven.SideravenWhatsNew
import pt.dweep.sideraven.UpdateCheck
import pt.dweep.sideraven.parseChangelog

/** How hard a swipe has to be to dismiss the sheet, as Fenix's other sheets. */
private const val HIDING_FRICTION = 0.9f

/** The first-frame peek before the fixed header reports its height. */
private const val DEFAULT_PEEK_DP = 220f

/** The peek that shows the fixed header: its height plus the sheet's top inset (ticket 57). */
internal fun headerPeek(
    headerHeightPx: Int,
    topInsetPx: Int,
): Int = headerHeightPx + topInsetPx

/**
 * Updates & notes (tickets 36, 37 and 57): the update check above the changelog. The sheet opens
 * at a partial peek sized to the fixed header, expands to the notes, and dismisses on a swipe
 * down. The header sits outside the scroll, so the partial state can never show mid-note text.
 */
class SideravenWhatsNewSheet : BottomSheetDialogFragment() {
    private val scrollReset = MutableStateFlow(0)
    private var headerHeightPx = 0
    private var sheetView: View? = null

    private val scrollCallback =
        object : BottomSheetBehavior.BottomSheetCallback() {
            override fun onStateChanged(
                bottomSheet: View,
                newState: Int,
            ) {
                // The peek is the header; collapsing must not leave the notes mid-scroll.
                if (newState == BottomSheetBehavior.STATE_COLLAPSED) scrollReset.value += 1
            }

            override fun onSlide(
                bottomSheet: View,
                slideOffset: Float,
            ) = Unit
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View =
        ComposeView(requireContext()).apply {
            setContent {
                FirefoxTheme {
                    SideravenWhatsNewContent(
                        onDismiss = { dismiss() },
                        onOpenUrl = ::openUrl,
                        onHeaderHeight = ::updatePeek,
                        scrollReset = scrollReset,
                    )
                }
            }
        }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog =
        super.onCreateDialog(savedInstanceState).apply {
            setOnShowListener {
                val bottomSheet = findViewById<View?>(materialR.id.design_bottom_sheet) ?: return@setOnShowListener
                // Edge to edge: the sheet keeps the status bar inset; Compose handles the navigation one.
                ViewCompat.setOnApplyWindowInsetsListener(bottomSheet) { view, insets ->
                    view.setPadding(0, insets.top(), 0, 0)
                    updatePeek(headerHeightPx)
                    insets
                }
                // The legacy dialog's square container must not paint behind the rounded Surface.
                bottomSheet.setBackgroundResource(android.R.color.transparent)
                dialog?.window?.setNavigationBarColorCompat(AndroidColor.TRANSPARENT)
            }
        }

    override fun onStart() {
        super.onStart()
        val bottomSheet = dialog?.findViewById<View?>(materialR.id.design_bottom_sheet) ?: return
        sheetView = bottomSheet
        BottomSheetBehavior.from(bottomSheet).apply {
            removeBottomSheetCallback(scrollCallback)
            addBottomSheetCallback(scrollCallback)
            setFitToContents(true)
            skipCollapsed = false
            hideFriction = HIDING_FRICTION
            // The measured header replaces this on the first frame.
            peekHeight = (resources.displayMetrics.density * DEFAULT_PEEK_DP).toInt()
            state = BottomSheetBehavior.STATE_COLLAPSED
        }
        updatePeek(headerHeightPx)
    }

    override fun onDestroyView() {
        sheetView?.let { BottomSheetBehavior.from(it).removeBottomSheetCallback(scrollCallback) }
        sheetView = null
        super.onDestroyView()
    }

    override fun onDismiss(dialog: DialogInterface) {
        // The button, Back, a swipe and a tap outside all mark this version seen; write off-main.
        context?.let { ctx ->
            val app = ctx.applicationContext
            CoroutineScope(Dispatchers.IO).launch { SideravenWhatsNew.markSeen(app) }
        }
        super.onDismiss(dialog)
    }

    /** The browser handles the APK download and the sideload prompt, as the install FAQ says. */
    private fun openUrl(url: String) {
        if (url.isBlank()) return
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(requireContext(), R.string.sideraven_updates_open_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /** Keeps the partial peek exactly at the fixed header, including the sheet's top inset. */
    private fun updatePeek(headerPx: Int) {
        if (headerPx <= 0) return
        headerHeightPx = headerPx
        val bottomSheet = sheetView ?: dialog?.findViewById<View?>(materialR.id.design_bottom_sheet) ?: return
        BottomSheetBehavior.from(bottomSheet).peekHeight = headerPeek(headerPx, bottomSheet.paddingTop)
    }
}

@Composable
internal fun SideravenWhatsNewContent(
    onDismiss: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onHeaderHeight: (Int) -> Unit,
    scrollReset: StateFlow<Int>,
) {
    val context = LocalContext.current
    val version = SideravenWhatsNew.CURRENT_VERSION
    val check by SideravenUpdateRepository.result.collectAsState()
    val scope = rememberCoroutineScope()
    val reset by scrollReset.collectAsState()
    val notesScroll = rememberScrollState()
    val changelog by
        produceState<Result<String>?>(null, version) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.assets.open("$version.md").bufferedReader().use { it.readText() }
                    }
                }
        }
    // The launch check usually got here first; a sheet opened without one checks now.
    LaunchedEffect(Unit) {
        if (SideravenUpdateRepository.cached() == null) SideravenUpdateRepository.check()
    }
    // Every collapse sends the notes back to the top, so the partial never holds a stale position.
    LaunchedEffect(reset) {
        notesScroll.scrollTo(0)
    }
    Surface(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .navigationBarsPadding(),
        ) {
            // The fixed header: what the partial state shows, and what the peek is measured to.
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coordinates -> onHeaderHeight(coordinates.size.height) },
            ) {
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .align(Alignment.CenterHorizontally)
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.sideraven_ic_icon_preview_raven_yellow),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.sideraven_updates_label),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Text(
                        text = stringResource(R.string.sideraven_updates_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.sideraven_updates_on_version, version),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    UpdateStatus(
                        check = check,
                        onRetry = { scope.launch { SideravenUpdateRepository.check(force = true) } },
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }
            // The notes and the update's details scroll under the fixed header.
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(notesScroll)
                        .padding(horizontal = 24.dp),
            ) {
                UpdateDetails(check = check, onOpenUrl = onOpenUrl)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    text = stringResource(R.string.sideraven_updates_notes_title, version),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(8.dp))
                when {
                    changelog == null -> Unit
                    changelog?.isSuccess == true -> ChangelogBlocks(changelog!!.getOrThrow())
                    else ->
                        Text(
                            text = stringResource(R.string.sideraven_updates_notes_missing),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                }
                Spacer(Modifier.height(16.dp))
                OutlinedButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.sideraven_updates_dismiss))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/**
 * The always-visible update line: checking, up to date with a recheck, failed with a retry, or the
 * new version. The new version's notes and download actions live below, in the scroll.
 */
@Composable
private fun UpdateStatus(
    check: UpdateCheck?,
    onRetry: () -> Unit,
) {
    when (check) {
        null, UpdateCheck.Checking ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.sideraven_updates_checking),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        UpdateCheck.UpToDate ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sideraven_updates_up_to_date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.sideraven_updates_check))
                }
            }
        UpdateCheck.Failed ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.sideraven_updates_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onRetry) {
                    Text(stringResource(R.string.sideraven_updates_check))
                }
            }
        is UpdateCheck.Available ->
            Text(
                text = stringResource(R.string.sideraven_updates_new_version, check.update.version),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
    }
}

/** The new release's notes and download actions, shown only when a newer release exists. */
@Composable
private fun UpdateDetails(
    check: UpdateCheck?,
    onOpenUrl: (String) -> Unit,
) {
    if (check !is UpdateCheck.Available) return
    ChangelogBlocks(check.update.notes)
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        check.update.apkUrl?.let { url ->
            OutlinedButton(onClick = { onOpenUrl(url) }) {
                Text(stringResource(R.string.sideraven_updates_get))
            }
            Spacer(Modifier.width(8.dp))
        }
        if (check.update.releaseUrl.isNotBlank()) {
            TextButton(onClick = { onOpenUrl(check.update.releaseUrl) }) {
                Text(stringResource(R.string.sideraven_updates_release_page))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

/** The changelog's headings, bullets, paragraphs and images, shared by the update and the notes. */
@Composable
private fun ChangelogBlocks(text: String) {
    parseChangelog(text).forEach { block ->
        when (block) {
            is ChangelogBlock.Heading -> {
                Spacer(Modifier.height(12.dp))
                Text(
                    text = block.text,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            is ChangelogBlock.Bullet -> {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        text = "•",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(8.dp))
                    ChangelogInline(
                        text = block.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            is ChangelogBlock.Paragraph ->
                ChangelogInline(
                    text = block.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            is ChangelogBlock.Image -> ChangelogImage(alt = block.alt, path = block.path)
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** The tallest a changelog image may be in the sheet; wider screens centre it instead. */
private val CHANGELOG_IMAGE_MAX_HEIGHT = 320.dp

/**
 * A changelog image, bundled in the app's assets under its file name. An image the app does not
 * have (newer release notes read by an older app) is skipped rather than shown broken.
 */
@Composable
private fun ChangelogImage(
    alt: String,
    path: String,
) {
    val asset = path.substringAfterLast('/')
    if (asset.endsWith(".gif", ignoreCase = true) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        AnimatedChangelogImage(alt = alt, asset = asset)
    } else {
        BitmapChangelogImage(alt = alt, asset = asset)
    }
}

@Composable
private fun BitmapChangelogImage(
    alt: String,
    asset: String,
) {
    val context = LocalContext.current
    val bitmap by
        produceState<Bitmap?>(null, asset) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        context.assets.open(asset).use { BitmapFactory.decodeStream(it) }
                    }.getOrNull()
                }
        }
    bitmap?.let { image ->
        ChangelogImageFrame(ratio = image.width / image.height.toFloat()) {
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = alt,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@RequiresApi(Build.VERSION_CODES.P)
@Composable
private fun AnimatedChangelogImage(
    alt: String,
    asset: String,
) {
    val context = LocalContext.current
    val drawable by
        produceState<Drawable?>(null, asset) {
            value =
                withContext(Dispatchers.IO) {
                    runCatching {
                        ImageDecoder.decodeDrawable(ImageDecoder.createSource(context.assets, asset))
                    }.getOrNull()
                }
        }
    drawable?.let { image ->
        val animated = image as? AnimatedImageDrawable
        LaunchedEffect(animated) { animated?.start() }
        DisposableEffect(animated) {
            onDispose { animated?.stop() }
        }
        ChangelogImageFrame(ratio = image.intrinsicWidth / image.intrinsicHeight.toFloat()) {
            AndroidView(
                factory = { ctx ->
                    ImageView(ctx).apply {
                        setImageDrawable(image)
                        contentDescription = alt
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Fits the image to the sheet's width, capped in height so a square crop cannot fill the sheet. */
@Composable
private fun ChangelogImageFrame(
    ratio: Float,
    content: @Composable () -> Unit,
) {
    if (ratio <= 0f || !ratio.isFinite()) return
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val width = minOf(maxWidth, CHANGELOG_IMAGE_MAX_HEIGHT * ratio)
        Box(
            modifier =
                Modifier
                    .width(width)
                    .aspectRatio(ratio)
                    .clip(RoundedCornerShape(12.dp)),
        ) {
            content()
        }
    }
}

@Composable
private fun ChangelogInline(
    text: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Text(
        text = inlineChangelog(text),
        style = style,
        color = color,
        modifier = modifier,
    )
}

/** Bold `**...**` and monospace `` `...` `` spans; everything else is literal. */
internal fun inlineChangelog(text: String): AnnotatedString =
    buildAnnotatedString {
        val buffer = StringBuilder()
        var bold = false
        var code = false
        fun flush() {
            if (buffer.isEmpty()) return
            withStyle(
                SpanStyle(
                    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
                    fontFamily = if (code) FontFamily.Monospace else null,
                ),
            ) {
                append(buffer)
            }
            buffer.clear()
        }
        var index = 0
        while (index < text.length) {
            when {
                text.startsWith("**", index) -> {
                    flush()
                    bold = !bold
                    index += 2
                }
                text[index] == '`' -> {
                    flush()
                    code = !code
                    index += 1
                }
                else -> {
                    buffer.append(text[index])
                    index += 1
                }
            }
        }
        flush()
    }
