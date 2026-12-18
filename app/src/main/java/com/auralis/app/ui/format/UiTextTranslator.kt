package com.auralis.app.ui.format

import android.content.Context
import com.auralis.app.R

object UiTextTranslator {
    fun translate(context: Context, sourceText: String): String {
        if (context.resources.configuration.locales[0]?.language != "en") return sourceText
        val source = context.resources.getStringArray(R.array.ui_translation_source)
        val target = context.resources.getStringArray(R.array.ui_translation_target)
        if (source.size != target.size) return sourceText
        return source.indices
            .sortedByDescending { source[it].length }
            .fold(sourceText) { text, index ->
                if (source[index].isEmpty()) text else text.replace(source[index], target[index])
            }
    }
}
