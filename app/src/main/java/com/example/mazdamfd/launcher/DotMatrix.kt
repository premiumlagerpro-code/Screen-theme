package com.example.mazdamfd.launcher

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import java.text.Normalizer

/** 5 x 7 dot-matrix font for the radio's LCD, rows top to bottom. */
private val GLYPHS: Map<Char, Array<String>> = mapOf(
    'A' to arrayOf("01110","10001","10001","11111","10001","10001","10001"),
    'B' to arrayOf("11110","10001","10001","11110","10001","10001","11110"),
    'C' to arrayOf("01110","10001","10000","10000","10000","10001","01110"),
    'D' to arrayOf("11100","10010","10001","10001","10001","10010","11100"),
    'E' to arrayOf("11111","10000","10000","11110","10000","10000","11111"),
    'F' to arrayOf("11111","10000","10000","11110","10000","10000","10000"),
    'G' to arrayOf("01110","10001","10000","10111","10001","10001","01111"),
    'H' to arrayOf("10001","10001","10001","11111","10001","10001","10001"),
    'I' to arrayOf("01110","00100","00100","00100","00100","00100","01110"),
    'J' to arrayOf("00111","00010","00010","00010","00010","10010","01100"),
    'K' to arrayOf("10001","10010","10100","11000","10100","10010","10001"),
    'L' to arrayOf("10000","10000","10000","10000","10000","10000","11111"),
    'M' to arrayOf("10001","11011","10101","10101","10001","10001","10001"),
    'N' to arrayOf("10001","10001","11001","10101","10011","10001","10001"),
    'O' to arrayOf("01110","10001","10001","10001","10001","10001","01110"),
    'P' to arrayOf("11110","10001","10001","11110","10000","10000","10000"),
    'Q' to arrayOf("01110","10001","10001","10001","10101","10010","01101"),
    'R' to arrayOf("11110","10001","10001","11110","10100","10010","10001"),
    'S' to arrayOf("01111","10000","10000","01110","00001","00001","11110"),
    'T' to arrayOf("11111","00100","00100","00100","00100","00100","00100"),
    'U' to arrayOf("10001","10001","10001","10001","10001","10001","01110"),
    'V' to arrayOf("10001","10001","10001","10001","10001","01010","00100"),
    'W' to arrayOf("10001","10001","10001","10101","10101","10101","01010"),
    'X' to arrayOf("10001","10001","01010","00100","01010","10001","10001"),
    'Y' to arrayOf("10001","10001","10001","01010","00100","00100","00100"),
    'Z' to arrayOf("11111","00001","00010","00100","01000","10000","11111"),
    '0' to arrayOf("01110","10001","10011","10101","11001","10001","01110"),
    '1' to arrayOf("00100","01100","00100","00100","00100","00100","01110"),
    '2' to arrayOf("01110","10001","00001","00010","00100","01000","11111"),
    '3' to arrayOf("11111","00010","00100","00010","00001","10001","01110"),
    '4' to arrayOf("00010","00110","01010","10010","11111","00010","00010"),
    '5' to arrayOf("11111","10000","11110","00001","00001","10001","01110"),
    '6' to arrayOf("00110","01000","10000","11110","10001","10001","01110"),
    '7' to arrayOf("11111","00001","00010","00100","01000","01000","01000"),
    '8' to arrayOf("01110","10001","10001","01110","10001","10001","01110"),
    '9' to arrayOf("01110","10001","10001","01111","00001","00010","01100"),
    ' ' to arrayOf("00000","00000","00000","00000","00000","00000","00000"),
    '.' to arrayOf("00000","00000","00000","00000","00000","01100","01100"),
    '-' to arrayOf("00000","00000","00000","11111","00000","00000","00000"),
    ':' to arrayOf("00000","01100","01100","00000","01100","01100","00000"),
    '/' to arrayOf("00000","00001","00010","00100","01000","10000","00000"),
    '\'' to arrayOf("01100","00100","01000","00000","00000","00000","00000"),
    '&' to arrayOf("01100","10010","10100","01000","10101","10010","01101"),
    '!' to arrayOf("00100","00100","00100","00100","00100","00000","00100"),
    '?' to arrayOf("01110","10001","00001","00010","00100","00000","00100"),
    '(' to arrayOf("00010","00100","01000","01000","01000","00100","00010"),
    ')' to arrayOf("01000","00100","00010","00010","00010","00100","01000"),
    ',' to arrayOf("00000","00000","00000","00000","01100","00100","01000"),
    '+' to arrayOf("00000","00100","00100","11111","00100","00100","00000"),
    '_' to arrayOf("00000","00000","00000","00000","00000","00000","11111"),
)

/** Upper case, accents removed (Č -> C, Đ -> D), unknown characters as '?'. */
fun lcdNormalize(text: String): String =
    Normalizer.normalize(text.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").uppercase()
        .map { if (GLYPHS.containsKey(it)) it else '?' }.joinToString("")

/**
 * One line of LCD text drawn as dots, 7 dots high. Long text scrolls. Unlit dots show faintly,
 * like the segments of a real LCD.
 */
@Composable
fun DotMatrixText(text: String, color: Color, modifier: Modifier) {
    val t = remember(text) { lcdNormalize(text) }
    var shift by remember(t) { mutableStateOf(0) }
    Canvas(modifier) {
        val pitch = size.height / 7f
        val r = pitch * 0.42f
        val cols = (size.width / pitch).toInt()
        // too long: slide left to the end, pause, slide back right, pause, ...
        val range = (t.length * 6 - 1 - cols).coerceAtLeast(0)
        val off = if (range == 0) 0 else {
            val pause = 14
            val p = shift % (2 * (range + pause))
            when {
                p < pause -> 0
                p < pause + range -> p - pause
                p < 2 * pause + range -> range
                else -> range - (p - 2 * pause - range)
            }
        }
        for (c in 0 until cols) {
            val col = c + off
            val ch = t.getOrNull(col / 6)
            val gx = col % 6
            val glyph = ch?.let { GLYPHS[it] }
            for (row in 0 until 7) {
                val lit = glyph != null && gx < 5 && glyph[row][gx] == '1'
                drawCircle(if (lit) color else color.copy(alpha = 0.10f), r,
                    Offset(c * pitch + pitch / 2, row * pitch + pitch / 2))
            }
        }
    }
    LaunchedEffect(t) {
        while (true) { delay(90); shift++ }
    }
}
