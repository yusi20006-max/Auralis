package com.auralis.app.ui.format

import android.content.Context
import com.auralis.app.R

object UiTextTranslator {
    fun translate(context: Context, sourceText: String): String {
        if (context.resources.configuration.locales[0]?.language != "en") return sourceText
        val source = context.resources.getStringArray(R.array.ui_translation_source)
        val target = context.resources.getStringArray(R.array.ui_translation_target)
        if (source.size != target.size) return sourceText

        val order = source.indices.sortedByDescending { source[it].length }
        for (index in order) {
            val captures = matchTemplate(source[index], sourceText) ?: continue
            val translatedTemplate = target[index]
            val tokens = Regex("""\$\{[^}]+}|\$[A-Za-z_][A-Za-z0-9_]*""")
            var captureIndex = 0
            return tokens.replace(translatedTemplate) {
                val captured = captures.getOrNull(captureIndex++) ?: it.value
                if (captured.matches(Regex("""[0-9۰-۹٠-٩.,:%٪ ]+"""))) {
                    toLatinDigits(captured)
                } else {
                    captured
                }
            }
        }
        return if (sourceText.matches(Regex("""[0-9۰-۹٠-٩.,:%٪ ]+"""))) {
            toLatinDigits(sourceText)
        } else {
            sourceText
        }
    }

    private fun matchTemplate(template: String, value: String): List<String>? {
        val pattern = StringBuilder("^")
        var index = 0
        while (index < template.length) {
            if (template.startsWith("\${", index)) {
                val end = template.indexOf('}', index + 2)
                if (end >= 0) {
                    pattern.append("(.+?)")
                    index = end + 1
                    continue
                }
            }
            if (template[index] == '$' && index + 1 < template.length &&
                (template[index + 1].isLetter() || template[index + 1] == '_')
            ) {
                index += 2
                while (index < template.length &&
                    (template[index].isLetterOrDigit() || template[index] == '_')
                ) {
                    index++
                }
                pattern.append("(.+?)")
                continue
            }
            pattern.append(Regex.escape(template[index].toString()))
            index++
        }
        pattern.append("$")
        val match = Regex(pattern.toString()).matchEntire(value) ?: return null
        return match.groupValues.drop(1)
    }

    private fun toLatinDigits(value: String): String = value.map { character ->
        when (character) {
            in '۰'..'۹' -> ('0'.code + character.code - '۰'.code).toChar()
            in '٠'..'٩' -> ('0'.code + character.code - '٠'.code).toChar()
            '٪' -> '%'
            else -> character
        }
    }.joinToString("")
}
