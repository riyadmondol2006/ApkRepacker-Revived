package com.riyadm.apkrepacker.ui.findresult

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import com.google.android.material.color.MaterialColors
import com.riyadm.apkrepacker.search.LineMatch
import com.riyadm.apkrepacker.utils.ProjectUtils
import java.io.File

/** Turns the matches of a text search into the groups of its result list, one per file. */
class MatchRows(context: Context) {

    private val matchColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorTertiaryContainer, 0)
    private val matchTextColor = MaterialColors.getColor(context, com.google.android.material.R.attr.colorOnTertiaryContainer, 0)

    fun groups(matches: List<LineMatch>): List<ParentData> =
        matches.groupBy { it.file }.map { (file, lines) -> ParentData(titleOf(file), lines.map(::row)) }

    /** The line number and the line with its first match highlighted. */
    private fun row(match: LineMatch): ChildData {
        val text = SpannableStringBuilder(match.lineNumber.toString().padStart(4)).append(" :")
        val start = text.length + match.start
        val end = text.length + match.end
        text.append(match.line)
        if (start < end) {
            text.setSpan(BackgroundColorSpan(matchColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(ForegroundColorSpan(matchTextColor), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        return ChildData(text, match.file.absolutePath, match.lineNumber)
    }

    companion object {
        /** A group's title: the path within the open project, or the absolute one for a file outside it. */
        private fun titleOf(file: File): String = file.absolutePath.removePrefix(ProjectUtils.getProjectPath() + "/")

        /** The absolute path of the file a group with this [title] stands for. */
        fun pathOf(title: String): String = if (title.startsWith("/")) title else ProjectUtils.getProjectPath() + "/" + title
    }
}
