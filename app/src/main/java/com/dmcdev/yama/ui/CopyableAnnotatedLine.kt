package com.dmcdev.yama.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle

internal data class CopyableAnnotatedLine(
    val annotatedText: AnnotatedString,
    val copyText: String? = null,
)

internal fun copyableAnnotatedLine(
    prefix: String,
    copyText: String?,
    suffix: String = "",
): CopyableAnnotatedLine {
    if (copyText == null) {
        return CopyableAnnotatedLine(annotatedText = AnnotatedString("$prefix--$suffix"))
    }

    return CopyableAnnotatedLine(
        annotatedText = buildAnnotatedString {
            append(prefix)
            withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) {
                append(copyText)
            }
            append(suffix)
        },
        copyText = copyText,
    )
}
