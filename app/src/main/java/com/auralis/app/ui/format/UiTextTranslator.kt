package com.auralis.app.ui.format

import android.content.Context
import com.auralis.app.R

object UiTextTranslator {
    fun translate(context: Context, sourceText: String): String {
        if (context.resources.configuration.locales[0]?.language != "en") return sourceText
        val source = context.resources.getStringArray(R.array.ui_translation_source)
        val target = context.resources.getStringArray(R.array.ui_translation_target)
        if (source.size != target.size) return sourceText
        val translated = source.indices
            .sortedByDescending { source[it].length }
            .fold(sourceText) { text, index ->
                if (source[index].isEmpty()) text else text.replace(source[index], target[index])
            }
        return translated.map { character ->
            when (character) {
                in '۰'..'۹' -> ('0'.code + character.code - '۰'.code).toChar()
                in '٠'..'٩' -> ('0'.code + character.code - '٠'.code).toChar()
                else -> character
            }
        }.joinToString("")
    }
}
