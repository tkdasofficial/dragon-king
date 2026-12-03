package com.dragonking.android.ui

import android.view.KeyEvent as AndroidKeyEvent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dragonking.android.BuildConfig
import com.dragonking.android.R
import com.dragonking.android.backend.EmailMasker
import com.dragonking.android.backend.GoogleUsernamePromptState
import com.dragonking.android.backend.HeavenOtpFlowState
import com.dragonking.android.backend.HeavenOtpStep
import com.dragonking.android.backend.SupportTicketViewModel
import com.dragonking.android.ui.theme.DragonAmber
import com.dragonking.android.ui.theme.DragonCrimson
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiEmeraldLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

private enum class AuthFrontendNotice {
    TERMS_OF_SERVICE,
    PRIVACY_POLICY,
    HELP_SUPPORT
}

private val AuthWhiteSurface = Color(0xFFF7F8FA)
private val AuthWhiteSurfacePressed = Color(0xFFE3E6EC)
private val AuthDarkInk = Color(0xFF151821)
private val AuthGoogleBlue = Color(0xFF1877F2)
private val AuthGoogleBluePressed = Color(0xFF1360C4)

@Composable
internal fun AuthDragonBackgroundLayer(
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF080303))
    ) {
        Image(
            painter = painterResource(id = R.drawable.dragon_king_auth_background),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .testTag("auth_dragon_background")
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x4D080304),
                        0.18f to Color.Transparent,
                        0.55f to Color.Transparent,
                        0.80f to Color(0x88080304),
                        1.0f to Color(0xCC080304)
                    )
                )
        )
    }
}

/**
 * Full-bleed Authentication Selection Screen with strict online-only login gating:
 * both Terms of Service and Privacy Policy checkboxes must be checked before any
 * HEAVEN OTP, Google Sign-In, or online Guest action is permitted.
 */
@Composable
fun AuthSelectionScreen(
    onContinueAsGuest: () -> Unit,
    authBusy: Boolean = false,
    authErrorMessage: String? = null,
    authStatusMessage: String? = null,
    supportTickets: List<SupportTicketViewModel> = emptyList(),
    onOpenHeavenOtp: () -> Unit = {},
    onGoogleSignIn: () -> Unit = {},
    onSubmitSupportTicket: (category: String, subject: String, description: String) -> Unit = { _, _, _ -> },
    onClearAuthFeedback: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var termsChecked by rememberSaveable { mutableStateOf(false) }
    var privacyChecked by rememberSaveable { mutableStateOf(false) }
    var policyWarningVisible by rememberSaveable { mutableStateOf(false) }
    var activeNotice by remember { mutableStateOf<AuthFrontendNotice?>(null) }
    var showSupportDialog by remember { mutableStateOf(false) }

    val policiesAccepted = termsChecked && privacyChecked

    fun runWithPolicyCheck(action: () -> Unit) {
        if (!policiesAccepted) {
            policyWarningVisible = true
            return
        }
        policyWarningVisible = false
        onClearAuthFeedback()
        action()
    }

    val versionLabel = remember {
        BuildConfig.VERSION_NAME.substringBefore("-").ifBlank { "1.0.0" }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF080303))
            .testTag("auth_selection_screen")
    ) {
        AuthDragonBackgroundLayer(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            val wideLandscape = maxWidth >= 600.dp
            val compactHeight = maxHeight < 360.dp

            // Top-Left Version Badge
            AuthVersionBadge(
                version = versionLabel,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .testTag("auth_version_badge")
            )

            // Top-Right Game Wordmark
            AuthTopRightWordmark(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .testTag("auth_brand_wordmark")
            )

            if (wideLandscape) {
                val sideMaxWidth = ((maxWidth - 238.dp) / 2f).coerceAtLeast(156.dp)

                // Bottom-Left Consent Checkboxes
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .widthIn(max = sideMaxWidth),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    AuthCompactCheckboxRow(
                        checked = termsChecked,
                        onCheckedChange = {
                            termsChecked = it
                            if (it && privacyChecked) policyWarningVisible = false
                        },
                        prefixText = stringResource(R.string.auth_terms_prefix),
                        linkText = stringResource(R.string.auth_terms_link),
                        onLinkClick = { activeNotice = AuthFrontendNotice.TERMS_OF_SERVICE },
                        rowTag = "auth_terms_row",
                        checkboxTag = "auth_terms_checkbox",
                        linkTag = "auth_terms_link"
                    )
                    AuthCompactCheckboxRow(
                        checked = privacyChecked,
                        onCheckedChange = {
                            privacyChecked = it
                            if (termsChecked && it) policyWarningVisible = false
                        },
                        prefixText = stringResource(R.string.auth_privacy_prefix),
                        linkText = stringResource(R.string.auth_privacy_link),
                        onLinkClick = { activeNotice = AuthFrontendNotice.PRIVACY_POLICY },
                        rowTag = "auth_privacy_row",
                        checkboxTag = "auth_privacy_checkbox",
                        linkTag = "auth_privacy_link"
                    )
                }

                // Bottom-Center Floating Auth Button Stack
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(min = 196.dp, max = 236.dp)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (policyWarningVisible && !policiesAccepted) {
                        AuthPolicyWarningBanner()
                    }
                    AuthFloatingActionStack(
                        compactHeight = compactHeight,
                        onHeavenClick = { runWithPolicyCheck(onOpenHeavenOtp) },
                        onGoogleClick = { runWithPolicyCheck(onGoogleSignIn) },
                        onGuestClick = { runWithPolicyCheck(onContinueAsGuest) },
                        onMoreClick = { activeNotice = AuthFrontendNotice.HELP_SUPPORT },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(min = 196.dp, max = 264.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (policyWarningVisible && !policiesAccepted) {
                        AuthPolicyWarningBanner()
                    }
                    AuthFloatingActionStack(
                        compactHeight = compactHeight,
                        onHeavenClick = { runWithPolicyCheck(onOpenHeavenOtp) },
                        onGoogleClick = { runWithPolicyCheck(onGoogleSignIn) },
                        onGuestClick = { runWithPolicyCheck(onContinueAsGuest) },
                        onMoreClick = { activeNotice = AuthFrontendNotice.HELP_SUPPORT },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        AuthCompactCheckboxRow(
                            checked = termsChecked,
                            onCheckedChange = {
                                termsChecked = it
                                if (it && privacyChecked) policyWarningVisible = false
                            },
                            prefixText = stringResource(R.string.auth_terms_prefix),
                            linkText = stringResource(R.string.auth_terms_link),
                            onLinkClick = { activeNotice = AuthFrontendNotice.TERMS_OF_SERVICE },
                            rowTag = "auth_terms_row",
                            checkboxTag = "auth_terms_checkbox",
                            linkTag = "auth_terms_link"
                        )
                        AuthCompactCheckboxRow(
                            checked = privacyChecked,
                            onCheckedChange = {
                                privacyChecked = it
                                if (termsChecked && it) policyWarningVisible = false
                            },
                            prefixText = stringResource(R.string.auth_privacy_prefix),
                            linkText = stringResource(R.string.auth_privacy_link),
                            onLinkClick = { activeNotice = AuthFrontendNotice.PRIVACY_POLICY },
                            rowTag = "auth_privacy_row",
                            checkboxTag = "auth_privacy_checkbox",
                            linkTag = "auth_privacy_link"
                        )
                    }
                }
            }
        }

        activeNotice?.let { notice ->
            AuthFrontendInfoDialog(
                notice = notice,
                onOpenNotice = { activeNotice = it },
                onOpenSupportTickets = {
                    activeNotice = null
                    onClearAuthFeedback()
                    showSupportDialog = true
                },
                onDismiss = { activeNotice = null }
            )
        }

        if (showSupportDialog) {
            SupportTicketFormDialog(
                tickets = supportTickets,
                busy = authBusy,
                errorMessage = authErrorMessage,
                statusMessage = authStatusMessage,
                onSubmitTicket = onSubmitSupportTicket,
                onDismiss = {
                    onClearAuthFeedback()
                    showSupportDialog = false
                }
            )
        }

        val standaloneFeedback = if (!showSupportDialog) {
            authErrorMessage?.let { it to false } ?: authStatusMessage?.let { it to true }
        } else {
            null
        }
        standaloneFeedback?.let { (message, positive) ->
            AuthFeedbackDialog(
                message = message,
                isPositive = positive,
                onDismiss = onClearAuthFeedback
            )
        }
    }
}

@Composable
private fun AuthPolicyWarningBanner() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(3.dp))
            .background(Color(0xEB2A0E14))
            .border(0.9.dp, UiCrimsonLight, RoundedCornerShape(3.dp))
            .padding(horizontal = 8.dp, vertical = 5.dp)
            .testTag("auth_policy_warning")
    ) {
        Text(
            text = stringResource(R.string.auth_accept_policies_error),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 9.5.sp,
                lineHeight = 12.sp
            ),
            color = UiCrimsonLight,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun AuthVersionBadge(
    version: String,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(Color(0x9E0E1118), shape)
            .border(0.6.dp, Color(0x45FFFFFF), shape)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = version,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 8.5.sp,
                letterSpacing = 0.3.sp,
                fontFeatureSettings = "tnum"
            ),
            color = Color(0xFFF1F5F9),
            maxLines = 1
        )
    }
}

@Composable
private fun AuthTopRightWordmark(
    modifier: Modifier = Modifier
) {
    val textShadow = Shadow(
        color = Color(0xD9000000),
        offset = Offset(0f, 1.5f),
        blurRadius = 5f
    )
    Row(
        modifier = modifier.padding(top = 1.dp, end = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = "DRAGON",
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                letterSpacing = 1.2.sp,
                shadow = textShadow
            ),
            color = Color.White,
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(2.5.dp)
                .height(13.dp)
                .clip(RoundedCornerShape(1.5.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFFFFEA7A), DragonAmber, DragonCrimson)
                    )
                )
        )
        Text(
            text = "KING",
            style = MaterialTheme.typography.titleLarge.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Black,
                fontSize = 15.sp,
                letterSpacing = 1.2.sp,
                shadow = textShadow
            ),
            color = Color.White,
            maxLines = 1
        )
    }
}

@Composable
private fun AuthFloatingActionStack(
    compactHeight: Boolean,
    onHeavenClick: () -> Unit,
    onGoogleClick: () -> Unit,
    onGuestClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = if (compactHeight) 3.5.dp else 4.5.dp
    val primaryBtnHeight = if (compactHeight) 30.dp else 33.dp
    val secondaryBtnHeight = if (compactHeight) 28.dp else 31.dp

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(spacing)
    ) {
        // 1. Primary Full-Width White Button ("Sign in with HEAVEN")
        AuthCleanPillButton(
            backgroundColor = AuthWhiteSurface,
            pressedBackgroundColor = AuthWhiteSurfacePressed,
            contentColor = AuthDarkInk,
            borderColor = Color(0x33000000),
            onClick = onHeavenClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(primaryBtnHeight)
                .testTag("auth_heaven_button")
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_heaven_logo),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                colorFilter = ColorFilter.tint(AuthDarkInk),
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.auth_sign_in_heaven),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.1.sp
                ),
                color = AuthDarkInk,
                maxLines = 1
            )
        }

        // 2. Secondary Full-Width Blue Button ("Sign in with Google")
        AuthCleanPillButton(
            backgroundColor = AuthGoogleBlue,
            pressedBackgroundColor = AuthGoogleBluePressed,
            contentColor = Color.White,
            borderColor = Color(0x40FFFFFF),
            onClick = onGoogleClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(primaryBtnHeight)
                .testTag("auth_google_button")
        ) {
            Box(
                modifier = Modifier
                    .size(15.dp)
                    .clip(CircleShape)
                    .background(Color.White),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_google_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.size(10.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = stringResource(R.string.auth_sign_in_google),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 0.1.sp
                ),
                color = Color.White,
                maxLines = 1
            )
        }

        // 3. "or" Divider
        Text(
            text = stringResource(R.string.auth_or_divider),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.SemiBold,
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                shadow = Shadow(
                    color = Color(0xCC000000),
                    offset = Offset(0f, 1f),
                    blurRadius = 3f
                )
            ),
            color = Color(0xFFF1F5F9),
            textAlign = TextAlign.Center
        )

        // 4. Side-by-Side Equal White Buttons ("Guest" | "More")
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val guestDesc = stringResource(R.string.auth_guest_desc)
            AuthCleanPillButton(
                backgroundColor = AuthWhiteSurface,
                pressedBackgroundColor = AuthWhiteSurfacePressed,
                contentColor = AuthDarkInk,
                borderColor = Color(0x33000000),
                onClick = onGuestClick,
                modifier = Modifier
                    .weight(1f)
                    .height(secondaryBtnHeight)
                    .semantics { contentDescription = guestDesc }
                    .testTag("auth_guest_button")
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_guest_user),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(AuthDarkInk),
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = guestDesc,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.1.sp
                    ),
                    color = AuthDarkInk,
                    maxLines = 1
                )
            }

            val moreLabel = stringResource(R.string.auth_more)
            val helpDesc = stringResource(R.string.auth_help_support)
            AuthCleanPillButton(
                backgroundColor = AuthWhiteSurface,
                pressedBackgroundColor = AuthWhiteSurfacePressed,
                contentColor = AuthDarkInk,
                borderColor = Color(0x33000000),
                onClick = onMoreClick,
                modifier = Modifier
                    .weight(1f)
                    .height(secondaryBtnHeight)
                    .semantics { contentDescription = helpDesc }
                    .testTag("auth_help_support_button")
            ) {
                MoreEllipsisBadge(
                    circleColor = AuthDarkInk,
                    dotColor = AuthWhiteSurface,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = moreLabel,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp,
                        letterSpacing = 0.1.sp
                    ),
                    color = AuthDarkInk,
                    maxLines = 1
                )
            }
        }

        // Subtle baseline accent matching the clean grounded bar beneath the stack
        Box(
            modifier = Modifier
                .padding(top = 1.dp)
                .fillMaxWidth(0.92f)
                .height(1.dp)
                .background(Color(0x55FFFFFF), RoundedCornerShape(1.dp))
        )
    }
}

@Composable
private fun AuthCleanPillButton(
    backgroundColor: Color,
    pressedBackgroundColor: Color,
    contentColor: Color,
    borderColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "auth_pill_btn_scale"
    )
    val shape = RoundedCornerShape(2.5.dp)

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(elevation = 3.dp, shape = shape, clip = false)
            .clip(shape)
            .background(
                color = if (pressed) pressedBackgroundColor else backgroundColor,
                shape = shape
            )
            .border(0.6.dp, borderColor, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = contentColor),
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        content()
    }
}

@Composable
private fun MoreEllipsisBadge(
    circleColor: Color,
    dotColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val radius = size.minDimension / 2f
        drawCircle(color = circleColor, radius = radius)
        val dotRadius = size.minDimension * 0.095f
        val cy = size.height / 2f
        val cx = size.width / 2f
        val dx = size.width * 0.25f
        drawCircle(color = dotColor, radius = dotRadius, center = Offset(cx - dx, cy))
        drawCircle(color = dotColor, radius = dotRadius, center = Offset(cx, cy))
        drawCircle(color = dotColor, radius = dotRadius, center = Offset(cx + dx, cy))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AuthCompactCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    prefixText: String,
    linkText: String,
    onLinkClick: () -> Unit,
    rowTag: String,
    checkboxTag: String,
    linkTag: String
) {
    val textShadow = Shadow(
        color = Color(0xE6000000),
        offset = Offset(0f, 1f),
        blurRadius = 3f
    )
    Row(
        modifier = Modifier
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .size(width = 20.dp, height = 20.dp)
                .toggleable(
                    value = checked,
                    onValueChange = onCheckedChange,
                    role = Role.Checkbox
                )
                .testTag(checkboxTag),
            contentAlignment = Alignment.CenterStart
        ) {
            val boxShape = RoundedCornerShape(1.5.dp)
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(boxShape)
                    .background(if (checked) Color.White else Color(0x33000000), boxShape)
                    .border(1.dp, Color(0xEBFFFFFF), boxShape),
                contentAlignment = Alignment.Center
            ) {
                if (checked) {
                    Canvas(modifier = Modifier.size(8.dp)) {
                        val path = Path().apply {
                            moveTo(size.width * 0.14f, size.height * 0.52f)
                            lineTo(size.width * 0.42f, size.height * 0.80f)
                            lineTo(size.width * 0.86f, size.height * 0.22f)
                        }
                        drawPath(
                            path = path,
                            color = AuthDarkInk,
                            style = Stroke(
                                width = 1.6.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }
                }
            }
        }
        FlowRow(
            verticalArrangement = Arrangement.Center,
            horizontalArrangement = Arrangement.Start
        ) {
            Text(
                text = prefixText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    shadow = textShadow
                ),
                color = Color(0xEBFFFFFF),
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onCheckedChange(!checked) }
                )
            )
            Text(
                text = linkText,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    textDecoration = TextDecoration.Underline,
                    shadow = textShadow
                ),
                color = Color.White,
                modifier = Modifier
                    .clip(RoundedCornerShape(2.dp))
                    .clickable(
                        role = Role.Button,
                        onClick = onLinkClick
                    )
                    .padding(horizontal = 1.dp)
                    .testTag(linkTag)
            )
        }
    }
}

@Composable
private fun AuthFrontendInfoDialog(
    notice: AuthFrontendNotice,
    onOpenNotice: (AuthFrontendNotice) -> Unit,
    onOpenSupportTickets: () -> Unit,
    onDismiss: () -> Unit
) {
    val (title, body) = when (notice) {
        AuthFrontendNotice.TERMS_OF_SERVICE ->
            stringResource(R.string.auth_terms_link) to stringResource(R.string.auth_terms_preview_body)
        AuthFrontendNotice.PRIVACY_POLICY ->
            stringResource(R.string.auth_privacy_link) to stringResource(R.string.auth_privacy_preview_body)
        AuthFrontendNotice.HELP_SUPPORT ->
            stringResource(R.string.auth_help_support) to stringResource(R.string.auth_help_preview_body)
    }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = 380.dp)
                .dragonGlassPanel(
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
                .padding(18.dp)
                .testTag("auth_frontend_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.6.sp
                ),
                color = DragonGold,
                textAlign = TextAlign.Center
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                ),
                color = UiTextPrimary,
                textAlign = TextAlign.Center
            )
            if (notice == AuthFrontendNotice.HELP_SUPPORT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DragonTacticalButton(
                        label = stringResource(R.string.auth_terms_link),
                        fontSize = 10.5.sp,
                        onClick = { onOpenNotice(AuthFrontendNotice.TERMS_OF_SERVICE) },
                        tag = "auth_more_terms_button",
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )
                    DragonTacticalButton(
                        label = stringResource(R.string.auth_privacy_link),
                        fontSize = 10.5.sp,
                        onClick = { onOpenNotice(AuthFrontendNotice.PRIVACY_POLICY) },
                        tag = "auth_more_privacy_button",
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    )
                }
                DragonGoldActionButton(
                    label = "SUBMIT SUPPORT TICKET",
                    fontSize = 11.sp,
                    onClick = onOpenSupportTickets,
                    tag = "auth_open_support_ticket_button",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                )
            }
            DragonTacticalButton(
                label = stringResource(R.string.action_close),
                onClick = onDismiss,
                tag = "auth_frontend_dialog_close",
                modifier = Modifier
                    .width(136.dp)
                    .height(48.dp)
            )
        }
    }
}

/**
 * Complete 3-Step Passwordless HEAVEN Email OTP Popup:
 * Step 1: Enter email and request 8-digit OTP.
 * Step 2: 8 individual digit boxes (auto-advance, backspace-to-previous, paste, 60s countdown + Resend).
 * Step 3: Username-only creation for new/unclaimed accounts (no Age / Password fields).
 */
@Composable
internal fun HeavenEmailOtpDialog(
    state: HeavenOtpFlowState,
    onEmailChange: (String) -> Unit,
    onRequestOtp: () -> Unit,
    onOtpDigitChange: (Int, String) -> Unit,
    onPasteOtp: (String, Int) -> Unit,
    onResendOtp: () -> Unit,
    onVerifyOtp: () -> Unit,
    onBackToEmail: () -> Unit,
    onUsernameChange: (String) -> Unit,
    onSubmitUsername: () -> Unit,
    onDismiss: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = UiTextPrimary,
        unfocusedTextColor = UiTextPrimary,
        focusedContainerColor = UiGlassInset,
        unfocusedContainerColor = UiGlassInset,
        focusedBorderColor = DragonGold,
        unfocusedBorderColor = UiBorderSubtle,
        focusedLabelColor = DragonGold,
        unfocusedLabelColor = UiTextSecondary,
        cursorColor = DragonGold
    )

    val title = when {
        state.isUpgradeFromGuest && state.step == HeavenOtpStep.EMAIL_ENTRY -> "LINK HEAVEN EMAIL"
        state.step == HeavenOtpStep.EMAIL_ENTRY -> "HEAVEN EMAIL SIGN-IN"
        state.step == HeavenOtpStep.OTP_VERIFY -> "VERIFY 8-DIGIT CODE"
        else -> "CHOOSE USERNAME"
    }

    Dialog(
        onDismissRequest = { /* Locked: HEAVEN Auth pop-up closes ONLY when user taps [×] */ },
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        BackHandler(enabled = true) {
            // Keep HEAVEN Auth pop-up open on system Back press; only [×] closes it.
        }
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .widthIn(min = 310.dp, max = 460.dp)
                .fillMaxWidth(0.92f)
                .dragonGlassPanel(
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
                .testTag("heaven_otp_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = HudBodyFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        letterSpacing = 0.6.sp
                    ),
                    color = DragonGold
                )
                DragonCloseIconButton(
                    onClick = onDismiss,
                    visualSize = 30.dp,
                    iconSize = 12.dp,
                    contentDesc = "Close HEAVEN verification",
                    tag = "heaven_otp_close_button"
                )
            }

            // Step indicator bar
            val totalSteps = if (state.isUpgradeFromGuest) 2 else 3
            val currentIdx = when (state.step) {
                HeavenOtpStep.EMAIL_ENTRY -> 1
                HeavenOtpStep.OTP_VERIFY -> 2
                HeavenOtpStep.USERNAME_CREATION -> 3
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (stepNum in 1..totalSteps) {
                    val active = stepNum <= currentIdx
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .background(
                                color = if (active) DragonGold else UiBorderSubtle,
                                shape = RectangleShape
                            )
                    )
                }
            }

            when (state.step) {
                HeavenOtpStep.EMAIL_ENTRY -> {
                    Text(
                        text = if (state.isUpgradeFromGuest) {
                            "Link your Guest progress by verifying your email with an 8-digit code."
                        } else {
                            "Enter your email to receive an 8-digit HEAVEN sign-in verification code."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        ),
                        color = UiTextSecondary
                    )

                    OutlinedTextField(
                        value = state.emailInput,
                        onValueChange = onEmailChange,
                        label = { Text("Email Address") },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RectangleShape,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Email,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            if (!state.isBusy) onRequestOtp()
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("heaven_otp_email_input")
                    )

                    HeavenOtpFeedbackBanners(state.errorMessage, state.statusMessage)

                    DragonGoldActionButton(
                        label = if (state.isBusy) "SENDING OTP..." else "SEND 8-DIGIT OTP",
                        onClick = { if (!state.isBusy) onRequestOtp() },
                        tag = "heaven_otp_send_button",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                }

                HeavenOtpStep.OTP_VERIFY -> {
                    val masked = remember(state.emailInput) {
                        EmailMasker.mask(state.emailInput.trim()).ifBlank { state.emailInput.trim() }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Code sent to $masked",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = HudBodyFontFamily,
                                fontSize = 11.sp
                            ),
                            color = UiTextSecondary,
                            modifier = Modifier.weight(1f)
                        )
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable(enabled = !state.isBusy, onClick = onBackToEmail)
                                .padding(horizontal = 8.dp)
                                .testTag("heaven_otp_back_email_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Change",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    textDecoration = TextDecoration.Underline
                                ),
                                color = DragonGold
                            )
                        }
                    }

                    // 8 individual OTP boxes with auto-advance, backspace-to-previous, and multi-digit paste
                    OtpEightDigitBoxesRow(
                        digits = state.otpDigits,
                        enabled = !state.isBusy,
                        onDigitChange = onOtpDigitChange,
                        onPasteCode = onPasteOtp,
                        onCompleteDone = { if (!state.isBusy) onVerifyOtp() }
                    )

                    HeavenOtpFeedbackBanners(state.errorMessage, state.statusMessage)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val canResend = !state.isBusy && state.resendCooldownSeconds <= 0
                        DragonTacticalButton(
                            label = if (state.resendCooldownSeconds > 0) {
                                "RESEND (${state.resendCooldownSeconds}s)"
                            } else {
                                "RESEND OTP"
                            },
                            textColor = if (canResend) DragonGold else UiTextMuted,
                            borderColor = if (canResend) UiBorderGold else UiBorderSubtle,
                            fontSize = 10.5.sp,
                            onClick = { if (canResend) onResendOtp() },
                            tag = "heaven_otp_resend_button",
                            modifier = Modifier
                                .weight(0.45f)
                                .height(48.dp)
                        )
                        DragonGoldActionButton(
                            label = if (state.isBusy) "VERIFYING..." else "VERIFY CODE",
                            onClick = { if (!state.isBusy) onVerifyOtp() },
                            tag = "heaven_otp_verify_button",
                            modifier = Modifier
                                .weight(0.55f)
                                .height(48.dp)
                        )
                    }
                }

                HeavenOtpStep.USERNAME_CREATION -> {
                    Text(
                        text = stringResource(R.string.guest_create_subtitle),
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = HudBodyFontFamily,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp
                        ),
                        color = UiTextSecondary
                    )

                    OutlinedTextField(
                        value = state.usernameInput,
                        onValueChange = onUsernameChange,
                        label = { Text(stringResource(R.string.guest_username_label)) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.guest_username_placeholder),
                                color = UiTextMuted
                            )
                        },
                        singleLine = true,
                        colors = fieldColors,
                        shape = RectangleShape,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = {
                            if (!state.isBusy) onSubmitUsername()
                        }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("heaven_otp_username_input")
                    )

                    Text(
                        text = stringResource(R.string.guest_username_hint),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = UiTextMuted
                    )

                    HeavenOtpFeedbackBanners(state.errorMessage, state.statusMessage)

                    DragonGoldActionButton(
                        label = if (state.isBusy) "CREATING..." else "ENTER DRAGON KING",
                        onClick = { if (!state.isBusy) onSubmitUsername() },
                        tag = "heaven_otp_username_submit",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun HeavenOtpFeedbackBanners(
    errorMessage: String?,
    statusMessage: String?
) {
    errorMessage?.let { msg ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(UiCrimsonLight.copy(alpha = 0.14f), RectangleShape)
                .border(0.8.dp, UiCrimsonLight, RectangleShape)
                .padding(8.dp)
                .testTag("heaven_otp_error")
        ) {
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = UiCrimsonLight
            )
        }
    }

    statusMessage?.let { msg ->
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(UiEmeraldLight.copy(alpha = 0.14f), RectangleShape)
                .border(0.8.dp, UiEmeraldLight, RectangleShape)
                .padding(8.dp)
                .testTag("heaven_otp_status")
        ) {
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                color = UiEmeraldLight
            )
        }
    }
}

@Composable
private fun OtpEightDigitBoxesRow(
    digits: List<String>,
    enabled: Boolean,
    onDigitChange: (Int, String) -> Unit,
    onPasteCode: (String, Int) -> Unit,
    onCompleteDone: () -> Unit
) {
    val focusRequesters = remember { List(8) { FocusRequester() } }
    LaunchedEffect(Unit) {
        runCatching { focusRequesters.firstOrNull()?.requestFocus() }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("heaven_otp_boxes_row"),
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until 8) {
            val digitValue = digits.getOrElse(i) { "" }
            val hasValue = digitValue.isNotEmpty()
            BasicTextField(
                value = digitValue,
                onValueChange = { raw ->
                    val cleaned = raw.filter { it.isDigit() }
                    when {
                        cleaned.length >= 2 -> {
                            onPasteCode(cleaned, if (cleaned.length >= 8) 0 else i)
                            val targetIdx = ((if (cleaned.length >= 8) 0 else i) + cleaned.length).coerceAtMost(7)
                            runCatching { focusRequesters[targetIdx].requestFocus() }
                        }
                        cleaned.length == 1 -> {
                            onDigitChange(i, cleaned)
                            if (i < 7) {
                                runCatching { focusRequesters[i + 1].requestFocus() }
                            }
                        }
                        else -> {
                            onDigitChange(i, "")
                        }
                    }
                },
                enabled = enabled,
                singleLine = true,
                cursorBrush = SolidColor(DragonGold),
                textStyle = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = UiTextPrimary,
                    textAlign = TextAlign.Center
                ),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = if (i == 7) ImeAction.Done else ImeAction.Next
                ),
                keyboardActions = KeyboardActions(
                    onNext = { if (i < 7) runCatching { focusRequesters[i + 1].requestFocus() } },
                    onDone = { onCompleteDone() }
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .focusRequester(focusRequesters[i])
                    .onPreviewKeyEvent { keyEvent ->
                        if (keyEvent.nativeKeyEvent.action == AndroidKeyEvent.ACTION_DOWN &&
                            keyEvent.nativeKeyEvent.keyCode == AndroidKeyEvent.KEYCODE_DEL &&
                            digitValue.isEmpty() &&
                            i > 0
                        ) {
                            onDigitChange(i - 1, "")
                            runCatching { focusRequesters[i - 1].requestFocus() }
                            true
                        } else {
                            false
                        }
                    }
                    .testTag("heaven_otp_box_$i"),
                decorationBox = { innerTextField ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(UiGlassInset, RectangleShape)
                            .border(
                                width = if (hasValue) 1.2.dp else 0.9.dp,
                                color = if (hasValue) DragonGold else UiBorderSubtle,
                                shape = RectangleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        innerTextField()
                    }
                }
            )
        }
    }
}

/**
 * First-time Google Sign-In prompt collecting ONLY a unique alphanumeric username.
 */
@Composable
internal fun GoogleUsernamePromptDialog(
    state: GoogleUsernamePromptState,
    onUsernameChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onCancelSignOut: () -> Unit
) {
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = UiTextPrimary,
        unfocusedTextColor = UiTextPrimary,
        focusedContainerColor = UiGlassInset,
        unfocusedContainerColor = UiGlassInset,
        focusedBorderColor = DragonGold,
        unfocusedBorderColor = UiBorderSubtle,
        focusedLabelColor = DragonGold,
        unfocusedLabelColor = UiTextSecondary,
        cursorColor = DragonGold
    )

    Dialog(
        onDismissRequest = { if (!state.isBusy) onCancelSignOut() },
        properties = DialogProperties(
            dismissOnBackPress = !state.isBusy,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = 16.dp)
                .widthIn(min = 300.dp, max = 420.dp)
                .fillMaxWidth(0.88f)
                .dragonGlassPanel(
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = UiBorderGoldSoft,
                    borderWidth = 1.dp
                )
                .padding(16.dp)
                .testTag("google_username_dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "COMPLETE GOOGLE ACCOUNT",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    letterSpacing = 0.6.sp
                ),
                color = DragonGold
            )
            Text(
                text = stringResource(R.string.guest_create_subtitle),
                style = MaterialTheme.typography.bodySmall.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 11.5.sp
                ),
                color = UiTextSecondary
            )

            OutlinedTextField(
                value = state.usernameInput,
                onValueChange = onUsernameChange,
                label = { Text(stringResource(R.string.guest_username_label)) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.guest_username_placeholder),
                        color = UiTextMuted
                    )
                },
                singleLine = true,
                colors = fieldColors,
                shape = RectangleShape,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = {
                    if (!state.isBusy) onSubmit()
                }),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("google_username_input")
            )

            Text(
                text = stringResource(R.string.guest_username_hint),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                color = UiTextMuted
            )

            state.errorMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(UiCrimsonLight.copy(alpha = 0.14f), RectangleShape)
                        .border(0.8.dp, UiCrimsonLight, RectangleShape)
                        .padding(8.dp)
                        .testTag("google_username_error")
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                        color = UiCrimsonLight
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DragonTacticalButton(
                    label = stringResource(R.string.logout_cancel_action).uppercase(),
                    onClick = { if (!state.isBusy) onCancelSignOut() },
                    tag = "google_username_cancel",
                    modifier = Modifier
                        .weight(0.4f)
                        .height(48.dp)
                )
                DragonGoldActionButton(
                    label = if (state.isBusy) "SAVING..." else "CONTINUE",
                    onClick = { if (!state.isBusy) onSubmit() },
                    tag = "google_username_submit",
                    modifier = Modifier
                        .weight(0.6f)
                        .height(48.dp)
                )
            }
        }
    }
}

/**
 * Blocking runtime online-enforcement overlay displayed whenever connectivity or backend reachability
 * drops while the user is authenticated. Does not delete saved session tokens.
 */
@Composable
internal fun ConnectionLostBlockingOverlay(
    message: String,
    retrying: Boolean,
    onRetry: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xD605070B))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .padding(20.dp)
            .testTag("connection_lost_dialog"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(min = 280.dp, max = 420.dp)
                .dragonGlassPanel(
                    cornerRadius = 0.dp,
                    topColor = Color(0xF5211015),
                    bottomColor = Color(0xFA10090C),
                    borderColor = UiCrimsonLight,
                    borderWidth = 1.dp
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.connection_lost_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 0.8.sp
                ),
                color = UiCrimsonLight,
                textAlign = TextAlign.Center
            )
            Text(
                text = message.ifBlank { stringResource(R.string.startup_offline_error) },
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp
                ),
                color = UiTextPrimary,
                textAlign = TextAlign.Center
            )
            DragonGoldActionButton(
                label = if (retrying) "RECONNECTING..." else stringResource(R.string.connection_lost_retry),
                onClick = { if (!retrying) onRetry() },
                tag = "connection_lost_retry_button",
                modifier = Modifier
                    .width(180.dp)
                    .height(48.dp)
            )
        }
    }
}

@Composable
private fun AuthFeedbackDialog(
    message: String,
    isPositive: Boolean,
    onDismiss: () -> Unit
) {
    val accent = if (isPositive) Color(0xFF4ADE80) else UiCrimsonLight
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .widthIn(min = 260.dp, max = 380.dp)
                .dragonGlassPanel(
                    topColor = UiGlassTop,
                    bottomColor = UiGlassBottom,
                    borderColor = accent,
                    borderWidth = 1.dp
                )
                .padding(18.dp)
                .testTag("auth_feedback_dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (isPositive) "NOTICE" else "SIGN-IN STATUS",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                ),
                color = DragonGold
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 17.sp),
                color = UiTextPrimary,
                textAlign = TextAlign.Center
            )
            DragonTacticalButton(
                label = stringResource(R.string.action_close),
                onClick = onDismiss,
                tag = "auth_feedback_dialog_close",
                modifier = Modifier.width(136.dp).height(48.dp)
            )
        }
    }
}

