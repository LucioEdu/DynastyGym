package com.dynastygym.app.util

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Generador nativo de código QR estándar ISO/IEC 18004 (Versión 3-L, 29x29 módulos)
 * con corrección de errores Reed-Solomon para HU-07.
 */
object QrCodeGenerator {
    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) {
                x = x xor 0x11d
            }
        }
        for (i in 255 until 512) {
            gfExp[i] = gfExp[i - 255]
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return gfExp[gfLog[a] + gfLog[b]]
    }

    private fun rsGeneratorPoly(nsym: Int): IntArray {
        var g = intArrayOf(1)
        for (i in 0 until nsym) {
            val next = IntArray(g.size + 1)
            val factor = gfExp[i]
            for (j in g.indices) {
                next[j] = next[j] xor g[j]
                next[j + 1] = next[j + 1] xor gfMul(g[j], factor)
            }
            g = next
        }
        return g
    }

    private fun rsEncode(data: IntArray, nsym: Int): IntArray {
        val gen = rsGeneratorPoly(nsym)
        val res = IntArray(data.size + nsym)
        for (i in data.indices) res[i] = data[i]
        for (i in data.indices) {
            val coef = res[i]
            if (coef != 0) {
                for (j in 1 until gen.size) {
                    res[i + j] = res[i + j] xor gfMul(gen[j], coef)
                }
            }
        }
        return res.copyOfRange(data.size, res.size)
    }

    fun generateMatrix(content: String): Array<BooleanArray> {
        val rawBytes = content.toByteArray(Charsets.UTF_8).let {
            if (it.size > 53) it.copyOfRange(0, 53) else it
        }

        val bits = ArrayList<Int>(560)
        fun pushBits(value: Int, length: Int) {
            for (i in length - 1 downTo 0) {
                bits.add((value shr i) and 1)
            }
        }

        // Modo Byte (0100) + longitud de 8 bits
        pushBits(0b0100, 4)
        pushBits(rawBytes.size, 8)
        for (b in rawBytes) {
            pushBits(b.toInt() and 0xFF, 8)
        }

        val totalDataBits = 55 * 8
        val termBits = minOf(4, totalDataBits - bits.size)
        pushBits(0, termBits)
        while (bits.size % 8 != 0) {
            bits.add(0)
        }

        val dataCw = ArrayList<Int>(55)
        var i = 0
        while (i < bits.size) {
            var byteVal = 0
            for (b in 0 until 8) {
                byteVal = (byteVal shl 1) or bits[i + b]
            }
            dataCw.add(byteVal)
            i += 8
        }

        val padBytes = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (dataCw.size < 55) {
            dataCw.add(padBytes[padIdx % 2])
            padIdx++
        }

        val dataArray = dataCw.toIntArray()
        val eccArray = rsEncode(dataArray, 15)
        val allCw = IntArray(70)
        for (idx in dataArray.indices) allCw[idx] = dataArray[idx]
        for (idx in eccArray.indices) allCw[55 + idx] = eccArray[idx]

        val size = 29
        val modules = Array(size) { BooleanArray(size) }
        val isFunc = Array(size) { BooleanArray(size) }

        fun setFunc(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                modules[r][c] = dark
                isFunc[r][c] = true
            }
        }

        fun drawFinder(r0: Int, c0: Int) {
            for (r in -1..7) {
                for (c in -1..7) {
                    val rr = r0 + r
                    val cc = c0 + c
                    if (rr in 0 until size && cc in 0 until size) {
                        val dark = (r in 0..6 && c in 0..6) &&
                            (r == 0 || r == 6 || c == 0 || c == 6 || (r in 2..4 && c in 2..4))
                        setFunc(rr, cc, dark)
                    }
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Patrón de alineación Versión 3 en (22, 22)
        for (r in -2..2) {
            for (c in -2..2) {
                val dark = maxOf(kotlin.math.abs(r), kotlin.math.abs(c)) != 1
                setFunc(22 + r, 22 + c, dark)
            }
        }

        // Patrones de temporización
        for (idx in 8 until size - 8) {
            setFunc(6, idx, idx % 2 == 0)
            setFunc(idx, 6, idx % 2 == 0)
        }

        // Módulo oscuro fijo
        setFunc(21, 8, true)

        // Reservar información de formato
        for (idx in 0..8) {
            if (idx != 6) {
                isFunc[8][idx] = true
                isFunc[idx][8] = true
            }
        }
        for (idx in 0 until 8) {
            isFunc[8][size - 1 - idx] = true
        }
        for (idx in 0 until 7) {
            isFunc[size - 1 - idx][8] = true
        }

        val bitStream = IntArray(70 * 8)
        var sIdx = 0
        for (cw in allCw) {
            for (b in 7 downTo 0) {
                bitStream[sIdx++] = (cw shr b) and 1
            }
        }

        var bitIdx = 0
        var upward = true
        var col = size - 1
        while (col > 0) {
            if (col == 6) col--
            val rows = if (upward) (size - 1 downTo 0) else (0 until size)
            for (r in rows) {
                for (dc in intArrayOf(0, -1)) {
                    val c = col + dc
                    if (!isFunc[r][c]) {
                        var bit = if (bitIdx < bitStream.size) bitStream[bitIdx] else 0
                        bitIdx++
                        if ((r + c) % 2 == 0) {
                            bit = bit xor 1
                        }
                        modules[r][c] = (bit == 1)
                    }
                }
            }
            upward = !upward
            col -= 2
        }

        // Formato ECC-L + Máscara 0 -> 0x77C4
        val fmt = 0x77C4
        val fmtBits = IntArray(15) { idx -> (fmt shr (14 - idx)) and 1 }
        val tlCoords = arrayOf(
            8 to 0, 8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5, 8 to 7, 8 to 8,
            7 to 8, 5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8
        )
        for (idx in tlCoords.indices) {
            val (r, c) = tlCoords[idx]
            modules[r][c] = (fmtBits[idx] == 1)
        }
        val otherCoords = arrayOf(
            size - 1 to 8, size - 2 to 8, size - 3 to 8, size - 4 to 8,
            size - 5 to 8, size - 6 to 8, size - 7 to 8,
            8 to size - 8, 8 to size - 7, 8 to size - 6, 8 to size - 5,
            8 to size - 4, 8 to size - 3, 8 to size - 2, 8 to size - 1
        )
        for (idx in otherCoords.indices) {
            val (r, c) = otherCoords[idx]
            modules[r][c] = (fmtBits[idx] == 1)
        }

        return modules
    }
}

@Composable
fun QrCodeImage(
    content: String,
    modifier: Modifier = Modifier
) {
    val matrix = remember(content) { QrCodeGenerator.generateMatrix(content) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White)
            .padding(16.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val n = matrix.size
            val cellSize = minOf(size.width, size.height) / n.toFloat()
            val offsetX = (size.width - cellSize * n) / 2f
            val offsetY = (size.height - cellSize * n) / 2f

            for (r in 0 until n) {
                for (c in 0 until n) {
                    if (matrix[r][c]) {
                        drawRect(
                            color = Color.Black,
                            topLeft = Offset(offsetX + c * cellSize, offsetY + r * cellSize),
                            size = Size(cellSize + 0.5f, cellSize + 0.5f)
                        )
                    }
                }
            }
        }
    }
}
