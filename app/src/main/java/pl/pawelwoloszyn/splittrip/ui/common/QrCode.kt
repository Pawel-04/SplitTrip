package pl.pawelwoloszyn.splittrip.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter

/** Siatka kodu QR: true = czarne pole. Rozmiar 0 znaczy „najmniejszy możliwy”. */
fun qrMatrix(text: String): BitMatrix =
    QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 0))

/** FR-02: kod QR. Zawsze czarny na białym, także w ciemnym motywie, bo inaczej skanery go nie czytają. */
@Composable
fun QrCode(text: String) {
    val matrix = remember(text) { qrMatrix(text) }
    Canvas(
        modifier = Modifier
            .background(Color.White, RoundedCornerShape(12.dp))
            .padding(16.dp)
            .size(168.dp)
            .semantics { contentDescription = "Kod QR z zaproszeniem" }
    ) {
        val cell = size.width / matrix.width
        for (y in 0 until matrix.height) {
            for (x in 0 until matrix.width) {
                if (matrix.get(x, y)) {
                    // + 0.5f: pola lekko na siebie zachodzą, więc nie widać szpar
                    drawRect(Color.Black, Offset(x * cell, y * cell), Size(cell + 0.5f, cell + 0.5f))
                }
            }
        }
    }
}
