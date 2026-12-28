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
import androidx.compose.foundation.text.KeyboardActions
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.phoesai.waifuagent.ui.theme.WaifuPersona

private val ModalSurface = Color(0xFF0B1120)
private val ModalBorderLight = Color(0x33FFFFFF)
private val ModalInkPrimary = Color(0xFFF1F5F9)
private val ModalInkSecondary = Color(0xFF94A3B8)
private val ModalInkMuted = Color(0xFF64748B)

/**
 * `New project` Shared-File Workspace Modal (Frontend Backlog — Task F2.2).
 *
 * Self-contained OLED dark (`#0B1120`) dialog with zero dependencies on unmerged theme PRs
 * so CI compiles cleanly on `main`:
 * - Explains that chats in a project share one set of files.
 * - Single-line project name input (`e.g. "Home budget"`).
 * - Equal-width `Cancel` and `Save` buttons (`Save` enabled when name is non-blank).
 */
@Composable
fun NewProjectDialog(
    persona: WaifuPersona,
    initialName: String = "",
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var projectName by remember(initialName) { mutableStateOf(initialName) }
    val accent = persona.primaryAccent
    val canSave = projectName.isNotBlank()

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(ModalSurface)
                .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(24.dp))
                .padding(horizontal = 22.dp, vertical = 22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = "New project",
                color = ModalInkPrimary,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Text(
                text = "Chats in a project share one set of files: what one chat downloads or " +
                    "creates, the next can pick up right away. Good for things you finish over " +
                    "several sittings.",
                color = ModalInkSecondary,
                fontSize = 14.sp,
                lineHeight = 20.sp,
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(
                        1.dp,
                        if (canSave) accent.copy(alpha = 0.65f) else ModalBorderLight,
                        RoundedCornerShape(14.dp),
                    )
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (projectName.isEmpty()) {
                    Text(
                        text = "Project name, e.g. \"Home budget\"",
                        color = ModalInkMuted,
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    singleLine = true,
                    textStyle = TextStyle(color = ModalInkPrimary, fontSize = 15.sp),
                    cursorBrush = SolidColor(accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        if (canSave) onSave(projectName.trim())
                    }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, ModalBorderLight.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Cancel",
                        color = ModalInkPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (canSave) accent else Color.White.copy(alpha = 0.04f))
                        .border(
                            1.dp,
                            if (canSave) accent else ModalBorderLight.copy(alpha = 0.35f),
                            RoundedCornerShape(14.dp),
                        )
                        .clickable(enabled = canSave) { onSave(projectName.trim()) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Save",
                        color = if (canSave) Color.Black else ModalInkMuted,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
