package com.phoesai.waifuagent.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.liquidGlass

/**
 * Pairing dialog for Telegram Bot DMs.
 *
 * Captures the Bot Token (masked, stored in Android Keystore via [com.phoesai.waifuagent.data.security.SecretStore])
 * and the numeric Owner ID used by [com.phoesai.waifuagent.data.channel.TelegramChannelGuard] for owner-only lock.
 */
@Composable
fun TelegramPairingDialog(
    persona: WaifuPersona,
    isPaired: Boolean,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onSave: (botToken: String, ownerId: String) -> Unit,
    onDisconnect: () -> Unit,
) {
    var botToken by remember { mutableStateOf("") }
    var ownerId by remember { mutableStateOf("") }
    val accent = persona.primaryAccent
    val canSave = botToken.isNotBlank() && ownerId.isNotBlank()

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(accentColor = accent, cornerRadius = 24.dp)
                .padding(horizontal = 22.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Pair Telegram bot",
                color = WaifuThemeTokens.InkPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Text(
                text = "Enter your BotFather token and your numeric Telegram user ID. " +
                    "Only messages from this owner ID will be accepted.",
                color = WaifuThemeTokens.InkSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            )

            if (!errorMessage.isNullOrBlank()) {
                Text(
                    text = errorMessage,
                    color = WaifuThemeTokens.CrimsonPrimary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
            }

            PairingInputField(
                label = "BOT TOKEN",
                placeholder = "123456:ABC-DEF...",
                value = botToken,
                onValueChange = { botToken = it },
                accent = accent,
                visualTransformation = PasswordVisualTransformation(),
            )

            PairingInputField(
                label = "OWNER USER ID",
                placeholder = "e.g. 987654321",
                value = ownerId,
                onValueChange = { ownerId = it.filter(Char::isDigit) },
                accent = accent,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        color = WaifuThemeTokens.InkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (canSave) accent else Color.White.copy(alpha = 0.04f))
                        .border(
                            1.dp,
                            if (canSave) accent else WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.35f),
                            RoundedCornerShape(14.dp),
                        )
                        .clickable(enabled = canSave) { onSave(botToken.trim(), ownerId.trim()) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (isPaired) "Update" else "Save",
                        color = if (canSave) Color.Black else WaifuThemeTokens.InkMuted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (isPaired) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(WaifuThemeTokens.CrimsonPrimary.copy(alpha = 0.14f))
                        .border(
                            1.dp,
                            WaifuThemeTokens.CrimsonPrimary.copy(alpha = 0.5f),
                            RoundedCornerShape(14.dp),
                        )
                        .clickable(onClick = onDisconnect),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Disconnect Telegram",
                        color = WaifuThemeTokens.CrimsonPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun PairingInputField(
    label: String,
    placeholder: String,
    value: String,
    onValueChange: (String) -> Unit,
    accent: Color,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(
            text = label,
            color = accent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 1.sp,
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White.copy(alpha = 0.06f))
                .border(
                    1.dp,
                    if (value.isNotBlank()) accent.copy(alpha = 0.6f) else WaifuThemeTokens.GlassBorderLight,
                    RoundedCornerShape(12.dp),
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    color = WaifuThemeTokens.InkMuted,
                    fontSize = 13.sp,
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(color = WaifuThemeTokens.InkPrimary, fontSize = 14.sp),
                cursorBrush = SolidColor(accent),
                visualTransformation = visualTransformation,
                keyboardOptions = keyboardOptions,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
