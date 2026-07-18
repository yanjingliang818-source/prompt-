package com.workflowai.gemora.core.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.round
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import coil.compose.SubcomposeAsyncImageContent
import coil.request.ImageRequest
import java.io.File
import kotlin.math.roundToInt

@Composable
fun GemoraTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            // Use one unioned safe-area inset. This covers status bars, display
            // cutouts and landscape side insets without stacking two paddings.
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            )
            .heightIn(min = 64.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回")
            }
        } else {
            Spacer(Modifier.width(16.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        actions()
        Spacer(Modifier.width(4.dp))
    }
}

@Composable
fun GemoraAvatar(
    emoji: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    imagePath: String? = null,
    focalX: Float = 0.5f,
    focalY: Float = 0.5f,
    zoom: Float = 1f,
) {
    val context = LocalContext.current
    val imageFile = remember(imagePath) { imagePath?.let { resolveGemoraImage(context, it) } }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(GemoraTheme.brandBrush)
            .semantics { this.contentDescription = contentDescription ?: "Mora 头像" },
        contentAlignment = Alignment.Center,
    ) {
        if (imageFile != null) {
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context).data(imageFile).crossfade(true).build(),
                contentDescription = contentDescription ?: "Mora 头像",
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val safeZoom = zoom.coerceIn(1f, 4f)
                        scaleX = safeZoom
                        scaleY = safeZoom
                    },
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(
                    horizontalBias = focalX.coerceIn(0f, 1f) * 2f - 1f,
                    verticalBias = focalY.coerceIn(0f, 1f) * 2f - 1f,
                ),
                error = { Text(text = emoji, style = MaterialTheme.typography.headlineSmall) },
                loading = { Text(text = emoji, style = MaterialTheme.typography.headlineSmall) },
            )
        } else {
            Text(text = emoji, style = MaterialTheme.typography.headlineSmall)
        }
    }
}

/**
 * Draws a product background below all protocol surfaces.  The opacity only
 * affects the image layer; callers keep their own opaque/tinted UI surfaces.
 */
@Composable
fun MoraBackground(
    imagePath: String?,
    opacity: Float,
    focalX: Float = 0.5f,
    focalY: Float = 0.5f,
    zoom: Float = 1f,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val imageFile = remember(imagePath) { imagePath?.let { resolveGemoraImage(context, it) } }
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .clipToBounds(),
    ) {
        if (imageFile != null && opacity > 0f) {
            val safeZoom = zoom.coerceIn(1f, 3f)
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context).data(imageFile).crossfade(true).build(),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = opacity.coerceIn(0f, 1f)
                        scaleX = safeZoom
                        scaleY = safeZoom
                    },
                contentScale = ContentScale.Crop,
                alignment = BiasAlignment(
                    horizontalBias = focalX.coerceIn(0f, 1f) * 2f - 1f,
                    verticalBias = focalY.coerceIn(0f, 1f) * 2f - 1f,
                ),
                content = { SubcomposeAsyncImageContent() },
            )
        }
    }
}

private fun resolveGemoraImage(context: android.content.Context, path: String): File? {
    val file = if (path.startsWith("@stage/")) {
        File(context.cacheDir, "mora-media-staging/${path.removePrefix("@stage/")}")
    } else {
        File(context.filesDir, path)
    }
    return file.takeIf { it.exists() && it.isFile }
}

@Composable
fun GemoraStatusChip(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    val background = if (selected) GemoraTheme.extraColors.subtleBrand else MaterialTheme.colorScheme.surfaceVariant
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = background,
        contentColor = MaterialTheme.colorScheme.onSurface,
        onClick = onClick ?: {},
        enabled = onClick != null,
    ) {
        Row(
            modifier = Modifier.height(44.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.width(12.dp))
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
            Spacer(Modifier.width(12.dp))
        }
    }
}

@Composable
fun GemoraGradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent),
        contentPadding = PaddingValues(0.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .background(if (enabled) GemoraTheme.brandBrush else SolidColor(MaterialTheme.colorScheme.surfaceVariant)),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp), tint = Color.White)
                Spacer(Modifier.width(8.dp))
            }
            Text(text, color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * A controlled field that keeps Compose's TextFieldValue locally so Chinese IME
 * composition, cursor insertion and long paste are not reset by parent recomposition.
 */
@Composable
fun ImeAwareTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    supportingText: String? = null,
    maxLength: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    maxLines: Int = if (minLines == 1) 1 else Int.MAX_VALUE,
    enabled: Boolean = true,
    keyboardType: KeyboardType = KeyboardType.Text,
    password: Boolean = false,
    persistAcrossRecreation: Boolean = true,
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val localState = if (persistAcrossRecreation) {
        rememberSaveable(stateSaver = TextFieldValue.Saver) {
            mutableStateOf(TextFieldValue(value, TextRange(value.length)))
        }
    } else {
        remember { mutableStateOf(TextFieldValue(value, TextRange(value.length))) }
    }
    var localValue by localState
    LaunchedEffect(value) {
        if (value != localValue.text) {
            localValue = TextFieldValue(value, TextRange(value.length))
        }
    }
    OutlinedTextField(
        value = localValue,
        onValueChange = { next ->
            val accepted = if (next.text.length <= maxLength) {
                next
            } else {
                val clipped = next.text.take(maxLength)
                next.copy(
                    text = clipped,
                    selection = TextRange(next.selection.start.coerceAtMost(clipped.length)),
                    composition = null,
                )
            }
            localValue = accepted
            onValueChange(accepted.text)
        },
        modifier = modifier.fillMaxWidth(),
        enabled = enabled,
        label = label?.let { { Text(it) } },
        placeholder = placeholder?.let { { Text(it) } },
        supportingText = supportingText?.let { { Text(it) } },
        minLines = minLines,
        maxLines = maxLines,
        singleLine = maxLines == 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        trailingIcon = trailingIcon,
        shape = RoundedCornerShape(12.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = GemoraLavender,
            cursorColor = GemoraLavender,
        ),
    )
}

@Composable
fun GemoraEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(GemoraTheme.brandBrush),
            contentAlignment = Alignment.Center,
        ) {
            Text("✦", color = Color.White, style = MaterialTheme.typography.headlineLarge)
        }
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            GemoraGradientButton(actionLabel, onAction, Modifier.width(180.dp))
        }
    }
}
