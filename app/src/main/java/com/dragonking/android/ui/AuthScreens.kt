package com.dragonking.android.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dragonking.android.R
import com.dragonking.android.progression.GuestAccountFormState
import com.dragonking.android.ui.theme.DragonGold
import com.dragonking.android.ui.theme.HudBodyFontFamily
import com.dragonking.android.ui.theme.PixelFontFamily
import com.dragonking.android.ui.theme.UiBorderGold
import com.dragonking.android.ui.theme.UiBorderGoldSoft
import com.dragonking.android.ui.theme.UiBorderMuted
import com.dragonking.android.ui.theme.UiBorderSubtle
import com.dragonking.android.ui.theme.UiCrimsonLight
import com.dragonking.android.ui.theme.UiGlassBottom
import com.dragonking.android.ui.theme.UiGlassInset
import com.dragonking.android.ui.theme.UiGlassTop
import com.dragonking.android.ui.theme.UiTextMuted
import com.dragonking.android.ui.theme.UiTextPrimary
import com.dragonking.android.ui.theme.UiTextSecondary

/**
 * Offline-first Authentication Selection Screen shown strictly to first-time users after Stage 4 loading.
 * - Continue with Google: visibly unavailable / Coming Soon (never fakes auth)
 * - Continue with Email: visibly unavailable / Coming Soon (never fakes auth)
 * - Continue as Guest: fully functional primary CTA routing to Guest Account Creation
 */
@Composable
fun AuthSelectionScreen(
    onContinueAsGuest: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF09090D))
            .testTag("auth_selection_screen")
    ) {
        AtmosphericEmberBackdrop(modifier = Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            val wideLandscape = maxWidth >= 600.dp
            val compactHeight = maxHeight < 330.dp

            if (wideLandscape) {
                Row(
                    modifier = Modifier
                        .widthIn(max = 860.dp)
                        .fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Showcase Crest
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val emblemSize = if (compactHeight) 96.dp else 134.dp
                        Box(
                            modifier = Modifier
                                .size(emblemSize)
                                .border(1.5.dp, UiBorderGold, RectangleShape)
                                .background(Color(0xFF070403), RectangleShape)
                                .padding(4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_dragon_king_emblem),
                                contentDescription = stringResource(R.string.dragon_king_emblem_desc),
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = stringResource(R.string.lobby_title),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = PixelFontFamily,
                                fontSize = if (compactHeight) 17.sp else 21.sp,
                                letterSpacing = 2.sp
                            ),
                            color = DragonGold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.startup_banner_subtitle),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 10.5.sp,
                                letterSpacing = 1.6.sp
                            ),
                            color = UiTextSecondary,
                            textAlign = TextAlign.Center
                        )
                    }

                    // Right Auth Panel
                    AuthOptionsPanel(
                        onContinueAsGuest = onContinueAsGuest,
                        compact = compactHeight,
                        modifier = Modifier
                            .weight(1.05f)
                            .widthIn(max = 420.dp)
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .widthIn(max = 440.dp)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    AuthOptionsPanel(
                        onContinueAsGuest = onContinueAsGuest,
                        compact = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthOptionsPanel(
    onContinueAsGuest: () -> Unit,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .dragonGlassPanel(
                topColor = UiGlassTop,
                bottomColor = UiGlassBottom,
                borderColor = UiBorderGoldSoft,
                borderWidth = 1.dp
            )
            .padding(horizontal = 20.dp, vertical = if (compact) 14.dp else 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(15.dp)
                    .background(DragonGold)
            )
            Text(
                text = stringResource(R.string.auth_title),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = HudBodyFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    letterSpacing = 1.2.sp
                ),
                color = DragonGold
            )
        }

        Text(
            text = stringResource(R.string.auth_subtitle),
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = 12.sp,
                lineHeight = 16.sp
            ),
            color = UiTextSecondary,
            modifier = Modifier.fillMaxWidth()
        )

        DisabledAuthOptionCard(
            label = stringResource(R.string.auth_continue_google),
            badge = stringResource(R.string.auth_coming_soon_badge),
            icon = PixelHudIconKind.CHARACTERS,
            tag = "auth_google_button"
        )

        DisabledAuthOptionCard(
            label = stringResource(R.string.auth_continue_email),
            badge = stringResource(R.string.auth_coming_soon_badge),
            icon = PixelHudIconKind.MAIL,
            tag = "auth_email_button"
        )

        Spacer(modifier = Modifier.height(2.dp))

        DragonGoldActionButton(
            label = stringResource(R.string.auth_continue_guest),
            icon = PixelHudIconKind.PLAY,
            iconSize = 17.dp,
            fontSize = 14.sp,
            letterSpacing = 1.0.sp,
            onClick = onContinueAsGuest,
            tag = "auth_guest_button",
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        )

        Text(
            text = stringResource(R.string.auth_offline_note),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                letterSpacing = 0.35.sp
            ),
            color = UiTextMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun DisabledAuthOptionCard(
    label: String,
    badge: String,
    icon: PixelHudIconKind,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .alpha(0.62f)
            .dragonGlassPanel(
                topColor = Color(0xCC161B26),
                bottomColor = Color(0xCC0D1119),
                borderColor = UiBorderMuted,
                borderWidth = 0.9.dp
            )
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(tag)
            .semantics {
                disabled()
                contentDescription = "$label — $badge"
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f)
        ) {
            PixelHudIcon(
                kind = icon,
                tint = UiTextMuted,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 12.5.sp,
                    letterSpacing = 0.4.sp
                ),
                color = UiTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Box(
            modifier = Modifier
                .background(Color(0x337E8AA3), RectangleShape)
                .border(0.8.dp, UiBorderSubtle, RectangleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 9.5.sp,
                    letterSpacing = 0.6.sp
                ),
                color = UiTextMuted,
                maxLines = 1,
                softWrap = false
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
            .background(Color(0xFF09090D))
            .testTag("guest_account_creation_screen")
    ) {
        AtmosphericEmberBackdrop(modifier = Modifier.fillMaxSize())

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
