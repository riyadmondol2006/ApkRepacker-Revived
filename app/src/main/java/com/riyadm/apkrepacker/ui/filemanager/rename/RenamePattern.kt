package com.riyadm.apkrepacker.ui.filemanager.rename

import android.content.Context
import androidx.annotation.StringRes
import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.ui.filemanager.holder.FileHolder

/**
 * Batch rename: a name pattern with [Token]s, followed by an optional find and replace. A run of
 * `#` becomes a sequence number padded to the run's length (`###` gives 001, 002, ...). With an
 * empty pattern, find and replace works on the file's current name.
 */
class RenamePattern(private val pattern: String, numberingStart: Int = 0) {

    enum class Token(val text: String, @StringRes val label: Int) {
        NUMBER("#", R.string.variable_digit),
        FULL_NAME("%N", R.string.variable_file_name_with_extension),
        NAME("%n", R.string.variable_file_name),
        EXTENSION("%E", R.string.variable_file_extension),
        SIZE("%S", R.string.variable_file_size),
        DATE("%D", R.string.variable_file_date),
        TIME("%T", R.string.variable_file_time),
    }

    private var next = numberingStart
    private var find: Regex? = null
    private var replacement = ""

    /** Also replaces [text] (a regular expression when [regex]) with [with] in the new name. */
    fun replace(text: String, with: String, regex: Boolean) {
        find = if (regex) Regex(text) else Regex(Regex.escape(text))
        replacement = if (regex) with else Regex.escapeReplacement(with)
    }

    /** The new name for [file]. Each call uses the next sequence number. */
    fun apply(file: FileHolder, context: Context): String {
        val out = StringBuilder()
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            when {
                c == '#' -> {
                    var end = i
                    while (end < pattern.length && pattern[end] == '#') end++
                    out.append((next++).toString().padStart(end - i, '0'))
                    i = end
                }
                c == '%' && i + 1 < pattern.length && valueOf(pattern[i + 1], file, context) != null -> {
                    out.append(valueOf(pattern[i + 1], file, context))
                    i += 2
                }
                else -> {
                    out.append(c)
                    i++
                }
            }
        }
        val name = out.toString()
        val regex = find ?: return name
        return regex.replace(name.ifEmpty { file.name }, replacement)
    }

    private fun valueOf(key: Char, file: FileHolder, context: Context): String? = when (key) {
        'N' -> file.name
        'n' -> if (file.extension.isEmpty()) file.name else file.name.removeSuffix("." + file.extension)
        'E' -> file.extension
        'S' -> file.getFormattedSize(context, false)
        'D' -> file.getFormattedModificationDate(context).toString()
        'T' -> file.getFormattedHour(context).toString().replace(':', '-')
        else -> null
    }
}
