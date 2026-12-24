package pl.pawelwoloszyn.splittrip.ui.common

import android.content.Context
import android.content.Intent

/** Otwiera systemowe okno „Udostępnij” z podanym tekstem. */
fun shareText(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, null))
}
