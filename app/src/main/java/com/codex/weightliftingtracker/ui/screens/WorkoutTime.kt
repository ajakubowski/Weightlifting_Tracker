package com.codex.weightliftingtracker.ui.screens

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val started = DateTimeFormatter.ofPattern("MMM d, HH:mm")

internal fun startDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(started)

internal fun elapsedTime(seconds: Long): String {
    val hours = seconds / 3600
    val minutes = seconds / 60 % 60
    val rest = (seconds % 60).toString().padStart(2, '0')
    return when {
        hours >= 24 -> "${hours / 24}d ${hours % 24}h ${minutes}m"
        hours > 0 -> "$hours:${minutes.toString().padStart(2, '0')}:$rest"
        else -> "$minutes:$rest"
    }
}
