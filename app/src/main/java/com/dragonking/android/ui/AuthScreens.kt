package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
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
import com.dragonking.android.R
import com.dragonking.android.progression.GuestAccountFormState
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiGoldBorder
import com.dragonking.android.ui.theme.UiGoldDeep
import com.dragonking.android.ui.theme.UiGoldLight
import com.dragonking.android.ui.theme.UiGoldMid
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextOnGold
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

private enum class AuthFrontendNotice {
    HEAVEN_PREVIEW,
    GOOGLE_PREVIEW,
    TERMS_OF_SERVICE,
    PRIVACY_POLICY,
    HELP_SUPPORT
}

/**
 * Full-bleed Auth artwork backdrop (`dragon_king_auth_background`) with subtle atmospheric
 * contrast scrim so the artwork remains central while foreground controls stay crisp.
 */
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
                        0.0f to Color(0x26080303),
                        0.45f to Color.Transparent,
                        0.78f to Color(0x88080303),
                        1.0f to Color(0xCC080303)
                    )
                )
        )
    }
}

/**
 * Minimal, clean Frontend Authentication Screen.
 * Contains strictly the 5 stacked interactive elements over `dragon_king_auth_background`:
 * 1. Prominent HEAVEN button
 * 2. Equal-sized Google & Guest icon buttons side-by-side
 * 3. Terms of Service checkbox row (unchecked by default)
 * 4. Privacy Policy checkbox row (unchecked by default)
 * 5. Help & Support text button
 *
 * Only Guest sign-in proceeds into offline guest account creation / lobby.
 */
@Composable
fun AuthSelectionScreen(
    onContinueAsGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    var termsChecked by rememberSaveable { mutableStateOf(false) }
    var privacyChecked by rememberSaveable { mutableStateOf(false) }
    var activeNotice by remember { mutableStateOf<AuthFrontendNotice?>(null) }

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
                .padding(horizontal = 24.dp, vertical = 16.dp)
        ) {
            val wideLandscape = maxWidth >= 600.dp
            val compactHeight = maxHeight < 360.dp

            val panelAlignment = when {
                wideLandscape && compactHeight -> Alignment.CenterEnd
                wideLandscape -> Alignment.BottomEnd
                else -> Alignment.BottomCenter
            }

            Column(
                modifier = Modifier
                    .align(panelAlignment)
                    .padding(
                        end = if (wideLandscape) 12.dp else 0.dp,
                        bottom = if (compactHeight) 2.dp else 8.dp
                    )
                    .widthIn(min = 260.dp, max = 312.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xB80E090B), Color(0xD9070406))
                        ),
                        RoundedCornerShape(10.dp)
                    )
                    .border(
                        width = 0.8.dp,
                        color = UiBorderGoldSoft.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(
                        horizontal = 16.dp,
                        vertical = if (compactHeight) 12.dp else 16.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(if (compactHeight) 8.dp else 11.dp)
            ) {
                // 1. Primary HEAVEN CTA Button
                HeavenPrimaryButton(
                    label = stringResource(R.string.auth_heaven),
                    onClick = { activeNotice = AuthFrontendNotice.HEAVEN_PREVIEW },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("auth_heaven_button")
                )

                // 2. Side-by-side Equal-Sized Google & Guest Icon Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val googleDesc = stringResource(R.string.auth_google_desc)
                    AuthProviderIconButton(
                        iconRes = R.drawable.ic_google_logo,
                        contentDescriptionText = googleDesc,
                        tint = null,
                        onClick = { activeNotice = AuthFrontendNotice.GOOGLE_PREVIEW },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auth_google_button")
                    )

                    val guestDesc = stringResource(R.string.auth_guest_desc)
                    AuthProviderIconButton(
                        iconRes = R.drawable.ic_guest_user,
                        contentDescriptionText = guestDesc,
                        tint = Color(0xFFEDE8E0),
                        onClick = onContinueAsGuest,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("auth_guest_button")
                    )
                }

                // 3. Terms of Service Checkbox (unchecked by default)
                AuthPolicyCheckboxRow(
                    checked = termsChecked,
                    onCheckedChange = { termsChecked = it },
                    prefixText = stringResource(R.string.auth_terms_prefix),
                    linkText = stringResource(R.string.auth_terms_link),
                    onLinkClick = { activeNotice = AuthFrontendNotice.TERMS_OF_SERVICE },
                    rowTag = "auth_terms_row",
                    checkboxTag = "auth_terms_checkbox",
                    linkTag = "auth_terms_link"
                )

                // 4. Privacy Policy Checkbox (unchecked by default)
                AuthPolicyCheckboxRow(
                    checked = privacyChecked,
                    onCheckedChange = { privacyChecked = it },
                    prefixText = stringResource(R.string.auth_privacy_prefix),
                    linkText = stringResource(R.string.auth_privacy_link),
                    onLinkClick = { activeNotice = AuthFrontendNotice.PRIVACY_POLICY },
                    rowTag = "auth_privacy_row",
                    checkboxTag = "auth_privacy_checkbox",
                    linkTag = "auth_privacy_link"
                )

                // 5. Minimal Help & Support Text Button
                HelpSupportTextButton(
                    label = stringResource(R.string.auth_help_support),
                    onClick = { activeNotice = AuthFrontendNotice.HELP_SUPPORT },
                    modifier = Modifier.testTag("auth_help_support_button")
                )
            }
        }

        activeNotice?.let { notice ->
            AuthFrontendInfoDialog(
                notice = notice,
                onDismiss = { activeNotice = null }
            )
        }
    }
}

@Composable
private fun HeavenPrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "heaven_btn_scale"
    )
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                brush = Brush.verticalGradient(
                    colors = if (pressed) {
                        listOf(UiGoldMid, UiGoldDeep)
                    } else {
                        listOf(UiGoldLight, UiGoldMid, UiGoldDeep)
                    }
                ),
                shape = shape
            )
            .border(1.dp, if (pressed) UiGoldLight else UiGoldBorder, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                letterSpacing = 2.4.sp
            ),
            color = UiTextOnGold,
            maxLines = 1
        )
    }
}

@Composable
private fun AuthProviderIconButton(
    iconRes: Int,
    contentDescriptionText: String,
    tint: Color?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = tween(durationMillis = 80),
        label = "provider_icon_btn_scale"
    )
    val shape = RoundedCornerShape(6.dp)

    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(
                color = if (pressed) Color(0xF0221B1F) else Color(0xE0141013),
                shape = shape
            )
            .border(
                width = 0.9.dp,
                color = if (pressed) UiBorderGold else Color(0x668C7D6B),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = DragonGold),
                role = Role.Button,
                onClick = onClick
            )
            .semantics {
                contentDescription = contentDescriptionText
            },
        contentAlignment = Alignment.Center
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = tint?.let { ColorFilter.tint(it) },
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun AuthPolicyCheckboxRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    prefixText: String,
    linkText: String,
    onLinkClick: () -> Unit,
    rowTag: String,
    checkboxTag: String,
    linkTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(rowTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = CheckboxDefaults.colors(
                checkedColor = UiGoldMid,
                uncheckedColor = UiTextSecondary,
                checkmarkColor = UiTextOnGold
            ),
            modifier = Modifier.testTag(checkboxTag)
        )
        Spacer(modifier = Modifier.width(2.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = prefixText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontSize = 12.sp
                ),
                color = UiTextSecondary,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { onCheckedChange(!checked) }
                )
            )
            Text(
                text = linkText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    textDecoration = TextDecoration.Underline
                ),
                color = DragonGold,
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .clickable(
                        role = Role.Button,
                        onClick = onLinkClick
                    )
                    .padding(horizontal = 2.dp, vertical = 4.dp)
                    .testTag(linkTag)
            )
        }
    }
}

@Composable
private fun HelpSupportTextButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(shape)
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_help_support),
            contentDescription = null,
            colorFilter = ColorFilter.tint(UiTextSecondary),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = HudBodyFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                letterSpacing = 0.3.sp
            ),
            color = UiTextSecondary
        )
    }
}

@Composable
private fun AuthFrontendInfoDialog(
    notice: AuthFrontendNotice,
    onDismiss: () -> Unit
) {
    val (title, body) = when (notice) {
        AuthFrontendNotice.HEAVEN_PREVIEW ->
            stringResource(R.string.auth_heaven) to stringResource(R.string.auth_frontend_preview_notice)
        AuthFrontendNotice.GOOGLE_PREVIEW ->
            stringResource(R.string.auth_google_desc) to stringResource(R.string.auth_frontend_preview_notice)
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
 * Guest Account Creation Screen ("Create Your Account") collecting strict alphanumeric Username
 * and numeric Age, saving locally offline before entering the Dragon King Lobby.
 */
@Composable
fun GuestAccountCreationScreen(
    formState: GuestAccountFormState,
    onUsernameChange: (String) -> Unit,
    onAgeChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(enabled = !formState.isSubmitting) {
        onBack()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF080303))
            .testTag("guest_account_creation_screen")
    ) {
        AuthDragonBackgroundLayer(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            val compact = maxHeight < 340.dp
            val fieldColors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = UiTextPrimary,
                unfocusedTextColor = UiTextPrimary,
                focusedContainerColor = UiGlassInset,
                unfocusedContainerColor = UiGlassInset,
                focusedBorderColor = DragonGold,
                unfocusedBorderColor = UiBorderSubtle,
                errorBorderColor = UiCrimsonLight,
                focusedLabelColor = DragonGold,
                unfocusedLabelColor = UiTextSecondary,
                errorLabelColor = UiCrimsonLight,
                cursorColor = DragonGold
            )

            Column(
                modifier = Modifier
                    .widthIn(min = 320.dp, max = 520.dp)
                    .fillMaxWidth(0.82f)
                    .verticalScroll(rememberScrollState())
                    .dragonGlassPanel(
                        topColor = UiGlassTop,
                        bottomColor = UiGlassBottom,
                        borderColor = UiBorderGoldSoft,
                        borderWidth = 1.dp
                    )
                    .padding(horizontal = 20.dp, vertical = if (compact) 14.dp else 18.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 11.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .border(1.dp, UiBorderGold, RectangleShape)
                                .background(Color(0xFF070403), RectangleShape)
                                .padding(2.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_dragon_king_emblem),
                                contentDescription = null,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.guest_create_title),
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = HudBodyFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 17.sp,
                                    letterSpacing = 0.7.sp
                                ),
                                color = DragonGold,
                                modifier = Modifier.testTag("guest_create_title")
                            )
                            Text(
                                text = stringResource(R.string.guest_create_subtitle),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 11.5.sp),
                                color = UiTextSecondary
                            )
                        }
                    }

                    DragonCloseIconButton(
                        onClick = { if (!formState.isSubmitting) onBack() },
                        visualSize = 32.dp,
                        iconSize = 13.dp,
                        contentDesc = stringResource(R.string.guest_create_back),
                        tag = "guest_back_button"
                    )
                }

                // Player Username Field
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = formState.usernameInput,
                        onValueChange = onUsernameChange,
                        label = { Text(stringResource(R.string.guest_username_label)) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.guest_username_placeholder),
                                color = UiTextMuted
                            )
                        },
                        singleLine = true,
                        isError = formState.usernameError != null,
                        colors = fieldColors,
                        shape = RectangleShape,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guest_username_input")
                    )

                    if (formState.usernameError != null) {
                        Text(
                            text = formState.usernameError,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = UiCrimsonLight,
                            modifier = Modifier.testTag("guest_username_error")
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.guest_username_hint),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = UiTextMuted
                        )
                    }
                }

                // Age Field
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = formState.ageInput,
                        onValueChange = onAgeChange,
                        label = { Text(stringResource(R.string.guest_age_label)) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.guest_age_placeholder),
                                color = UiTextMuted
                            )
                        },
                        singleLine = true,
                        isError = formState.ageError != null,
                        colors = fieldColors,
                        shape = RectangleShape,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Number,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("guest_age_input")
                    )

                    if (formState.ageError != null) {
                        Text(
                            text = formState.ageError,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = UiCrimsonLight,
                            modifier = Modifier.testTag("guest_age_error")
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DragonTacticalButton(
                        label = stringResource(R.string.guest_create_back),
                        onClick = { if (!formState.isSubmitting) onBack() },
                        fontSize = 12.sp,
                        tag = "guest_cancel_button",
                        modifier = Modifier
                            .weight(0.35f)
                            .height(48.dp)
                    )
                    DragonGoldActionButton(
                        label = stringResource(R.string.guest_create_submit),
                        icon = PixelHudIconKind.PLAY,
                        iconSize = 16.dp,
                        fontSize = 13.sp,
                        onClick = { if (!formState.isSubmitting) onSubmit() },
                        tag = "guest_create_submit_button",
                        modifier = Modifier
                            .weight(0.65f)
                            .height(48.dp)
                    )
                }

                Text(
                    text = stringResource(R.string.guest_privacy_note),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = UiTextMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
