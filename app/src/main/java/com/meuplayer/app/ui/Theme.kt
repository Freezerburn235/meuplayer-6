package com.meuplayer.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

val Bg = Color(0xFF2B0B4C)
val Bar = Color(0xFF45146F)
val Muted = Color(0xFF9C7DBD)
val DefaultTint = Color(0xFF3B1A55)
val DialogBg = Color(0xFF2E2E2E)
val DangerRed = Color(0xFFFF6B6B)

/** Cor de destaque (ícone selecionado na barra de baixo). */
val Accent = Color(0xFFB794F6)

/** Fundo do player quando não há capa. */
val DefaultVivid = Color(0xFF7B5BC0)

/** Cores de fundo e de barra de uma página. */
class Palette(val bg: Color, val bar: Color)

/** Uma paleta por página da barra de baixo: roxo, escuro, lilás, índigo. */
val PagePalettes = listOf(
    Palette(Color(0xFF2B0B4C), Color(0xFF45146F)), // Biblioteca
    Palette(Color(0xFF1C0733), Color(0xFF2F0F52)), // Mais ouvidas
    Palette(Color(0xFF3B2468), Color(0xFF5B3D91)), // Discover (lilás)
    Palette(Color(0xFF200A3F), Color(0xFF361563)), // Jogos
)

val LocalPalette = compositionLocalOf { Palette(Bg, Bar) }

@Composable
fun MeuPlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Color.White,
            onPrimary = Bg,
            background = Bg,
            surface = Bg,
            onSurface = Color.White,
            onBackground = Color.White,
        ),
        typography = Typography(),
        content = content,
    )
}
