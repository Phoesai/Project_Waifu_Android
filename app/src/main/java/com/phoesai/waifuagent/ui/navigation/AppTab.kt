package com.phoesai.waifuagent.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.ui.graphics.vector.ImageVector

/** The five fixed tabs, with the header text each one shows. */
enum class AppTab(val title: String, val subtitle: String, val icon: ImageVector) {
    CHAT("PROJECT ALICE", "LIFEOS V1.0", Icons.Rounded.Forum),
    ASSISTANT("ASSISTANT", "TASKS & REMINDERS", Icons.Rounded.TaskAlt),
    BRAIN("BRAIN", "8-LEVEL MEMORY", Icons.Rounded.Psychology),
    TOOLS("TOOLS", "SHORTCUTS & ACTION AUDIT", Icons.Rounded.Handyman),
    CONTROL("CONTROL", "KEYS, PERSONA & VOICE", Icons.Rounded.Tune),
}
