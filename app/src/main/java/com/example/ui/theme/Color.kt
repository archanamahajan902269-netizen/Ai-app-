package com.example.ui.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

// Brand Electric Blue & Royal Purple Accents
val ElectricBlue = Color(0xFF3B82F6)
val ElectricBlueBright = Color(0xFF60A5FA)
val ElectricBlueDeep = Color(0xFF2563EB)
val RoyalPurple = Color(0xFF7C3AED)
val RoyalPurpleBright = Color(0xFFA78BFA)
val IndigoAccent = Color(0xFF4F46E5)
val CyanSpark = Color(0xFF38BDF8)

// Light Mode Palette (Clean, crisp ChatGPT-inspired canvas)
val LightBackground = Color(0xFFF6F8FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFEDF2F9)
val LightSurfaceHigh = Color(0xFFE3EAF5)
val LightOutline = Color(0xFFD8E1EE)
val LightOnBackground = Color(0xFF0F172A)
val LightOnSurface = Color(0xFF0F172A)
val LightOnSurfaceVariant = Color(0xFF475569)

// Dark Mode Palette (Refined Midnight Obsidian)
val DarkBackground = Color(0xFF090D16)
val DarkSurface = Color(0xFF101726)
val DarkSurfaceVariant = Color(0xFF182235)
val DarkSurfaceHigh = Color(0xFF212E47)
val DarkOutline = Color(0xFF27344E)
val DarkOnBackground = Color(0xFFF1F5F9)
val DarkOnSurface = Color(0xFFF1F5F9)
val DarkOnSurfaceVariant = Color(0xFF94A3B8)

// Semantic
val SuccessGreen = Color(0xFF10B981)
val WarningAmber = Color(0xFFF59E0B)
val ErrorRed = Color(0xFFEF4444)
val ErrorRedDark = Color(0xFFF87171)

// Code block styling
val CodeBlockBgDark = Color(0xFF0B1120)
val CodeBlockHeaderDark = Color(0xFF162033)
val CodeBlockBgLight = Color(0xFF111827)
val CodeBlockHeaderLight = Color(0xFF1E293B)

// Reusable Brand Brushes
val AdiyamGradient = Brush.linearGradient(
    colors = listOf(ElectricBlue, IndigoAccent, RoyalPurple)
)

val AdiyamGradientHorizontal = Brush.horizontalGradient(
    colors = listOf(ElectricBlue, RoyalPurple)
)

val AdiyamCyanPurpleGradient = Brush.linearGradient(
    colors = listOf(CyanSpark, ElectricBlue, RoyalPurple)
)
