package com.example.biensoapp

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

object PlateRecognizer {
    private val recognizer =
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    // Chữ hay bị đọc nhầm thành số (ở vị trí phải là số)
    private val toDigit = mapOf(
        'O' to '0', 'Q' to '0', 'D' to '0', 'I' to '1', 'L' to '1',
        'Z' to '2', 'S' to '5', 'G' to '6', 'B' to '8'
    )

    // Số hay bị đọc nhầm thành chữ (ở vị trí phải là chữ)
    private val toLetter = mapOf('0' to 'D', '8' to 'B', '5' to 'S', '2' to 'Z', '6' to 'G')

    /** Trả về (biển số, loại xe) hoặc (null, null) nếu không nhận ra. */
    /** Trả về (biển số, loại xe) hoặc (null, null) nếu không nhận ra. */
    fun recognize(bitmap: Bitmap, onResult: (String?, String?) -> Unit) {
        recognizer.process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { result ->
                val plate = extract(result.text)
                if (plate == null) {
                    onResult(null, null)
                } else {
                    val lines = result.text.lines().count { it.isNotBlank() }
                    onResult(plate, loaiXe(plate, lines))
                }
            }
            .addOnFailureListener { onResult(null, null) }
    }

    // Mã 2 chữ cái chỉ dùng cho ô tô và xe đặc biệt (bạn có thể thêm mã khác)
    private val carSeries = setOf("LD", "NG", "NN", "QT", "DA")

    /**
     * 1. Series có số (29-B1)              -> Xe máy
     * 2. Series 1 chữ (29A, 30F)           -> Ô tô
     * 3. Series 2 chữ thuộc carSeries      -> Ô tô
     * 4. Series 2 chữ còn lại: xét số dòng -> 2 dòng là Xe máy, 1 dòng là Ô tô
     */
    fun loaiXe(plate: String, lines: Int = 1): String {
        val series = plate.substringBefore("-").drop(2)
        return when {
            series.any { it.isDigit() } -> "Xe máy"
            series.length == 1 -> "Ô tô"
            series in carSeries -> "Ô tô"
            else -> if (lines >= 2) "Xe máy" else "Ô tô"
        }
    }

    /** Tìm biển số trong văn bản OCR, trả về dạng chuẩn như 29A-12345. */
    private fun extract(text: String): String? {
        val s = text.uppercase().filter { it.isLetterOrDigit() }
        // Lượt 1: ký tự series bắt buộc là chữ thật. Lượt 2: cho phép sửa số thành chữ.
        for (strict in listOf(true, false)) {
            for (i in 0..(s.length - 7)) {
                for (len in 9 downTo 7) {
                    if (i + len > s.length) continue
                    parse(s.substring(i, i + len), strict)?.let { return it }
                }
            }
        }
        return null
    }

    private fun fixDigits(s: String): String? {
        val sb = StringBuilder()
        for (c in s) {
            when {
                c.isDigit() -> sb.append(c)
                toDigit.containsKey(c) -> sb.append(toDigit[c]!!)
                else -> return null
            }
        }
        return sb.toString()
    }

    private fun parse(c: String, strict: Boolean): String? {
        for (tail in 5 downTo 4) {
            val midLen = c.length - 2 - tail
            if (midLen !in 1..2) continue
            val head = fixDigits(c.substring(0, 2)) ?: continue
            val t = fixDigits(c.substring(c.length - tail)) ?: continue
            var m0 = c[2]
            if (!m0.isLetter()) {
                if (strict) continue
                m0 = toLetter[m0] ?: continue
            }
            val m1 = if (midLen == 2) c[3].toString() else ""
            return "$head$m0$m1-$t"
        }
        return null
    }
}