package com.riyadm.patchengine.parser

import com.riyadm.patchengine.PatchRule
import com.riyadm.patchengine.interfaces.IPatchContext
import com.riyadm.patchengine.rules.AddFilesRule
import com.riyadm.patchengine.rules.DummyRule
import com.riyadm.patchengine.rules.ExecuteDexRule
import com.riyadm.patchengine.rules.GotoRule
import com.riyadm.patchengine.rules.MatchAssignRule
import com.riyadm.patchengine.rules.MatchGotoRule
import com.riyadm.patchengine.rules.MergeRule
import com.riyadm.patchengine.rules.PatchRuleMatchReplace
import com.riyadm.patchengine.rules.RemoveFilesRule
import com.riyadm.patchengine.rules.SignatureReviseRule
import com.riyadm.patchengine.search.AppComponents
import com.riyadm.patchengine.search.RuleTarget
import com.riyadm.patchengine.search.Search

/** What follows a keyword. */
internal enum class ValueKind {
    /** One value on the next non-blank line, or a blank line for an empty value. */
    LINE,

    /** Like [LINE], but an integer. */
    NUMBER,

    /** All lines up to the rule's next keyword or its end. */
    BLOCK,

    /** Like [BLOCK] with one path per line: comments are allowed, and a line with a `[` ends it. */
    PATHS,
}

/** The parts of a patch a rule needs to know apart from its own body. */
internal class RuleSurroundings(val context: IPatchContext) {

    /** The app's classes from before the patch changes the manifest. */
    val components = AppComponents(context)

    /** The names of the patch's rules. Still being filled while the rules are built. */
    val names: MutableSet<String> = HashSet()
}

/** One kind of rule: its tag, its keywords and how to make the rule from what was written. */
internal class RuleSyntax(
    val tag: String,
    keywords: Map<String, ValueKind>,
    val build: (RuleBody, RuleSurroundings) -> PatchRule,
) {
    private val keywords = keywords.mapKeys { (word, _) -> "$word:" }

    val opening = "[$tag]"
    val closing = "[/$tag]"

    /** The kind of value a line announces when it is one of this rule's keywords, NAME included. */
    fun kindOf(line: PatchLine): ValueKind? = if (line.text == NAME) ValueKind.LINE else keywords[line.text]

    companion object {

        const val NAME = "NAME:"

        private val SEARCH = mapOf(
            "TARGET" to ValueKind.LINE,
            "MATCH" to ValueKind.BLOCK,
            "REGEX" to ValueKind.LINE,
            "DOTALL" to ValueKind.LINE,
        )

        private fun search(body: RuleBody, surroundings: RuleSurroundings) = Search(
            target = body.value("TARGET")?.takeUnless { it.isBlank }?.let {
                RuleTarget(it.text, it.number, surroundings.context, surroundings.components)
            },
            lines = body.texts("MATCH").orEmpty(),
            isRegex = body.flag("REGEX"),
            dotAll = body.flag("DOTALL"),
        )

        private val ALL = listOf(
            RuleSyntax("MATCH_REPLACE", SEARCH + ("REPLACE" to ValueKind.BLOCK)) { body, around ->
                PatchRuleMatchReplace(body.startLine, body.name, search(body, around), body.rawLines("REPLACE").joinToString("\n"))
            },
            RuleSyntax("MATCH_ASSIGN", SEARCH + ("ASSIGN" to ValueKind.BLOCK)) { body, around ->
                MatchAssignRule(body.startLine, body.name, search(body, around), body.texts("ASSIGN").orEmpty())
            },
            RuleSyntax("MATCH_GOTO", SEARCH + ("GOTO" to ValueKind.LINE)) { body, around ->
                MatchGotoRule(body.startLine, body.name, search(body, around), body.text("GOTO"), around.names)
            },
            RuleSyntax("GOTO", mapOf("GOTO" to ValueKind.LINE)) { body, around ->
                GotoRule(body.startLine, body.name, body.text("GOTO"), around.names)
            },
            RuleSyntax(
                "ADD_FILES",
                mapOf("SOURCE" to ValueKind.LINE, "TARGET" to ValueKind.LINE, "EXTRACT" to ValueKind.LINE),
            ) { body, _ ->
                AddFilesRule(body.startLine, body.name, body.text("SOURCE"), body.value("TARGET")?.text, body.flag("EXTRACT"))
            },
            RuleSyntax("REMOVE_FILES", mapOf("TARGET" to ValueKind.PATHS)) { body, _ ->
                RemoveFilesRule(body.startLine, body.name, body.texts("TARGET").orEmpty())
            },
            RuleSyntax("MERGE", mapOf("SOURCE" to ValueKind.LINE)) { body, _ ->
                MergeRule(body.startLine, body.name, body.text("SOURCE"))
            },
            RuleSyntax("SIGNATURE_REVISE", mapOf("TARGET" to ValueKind.LINE)) { body, _ ->
                SignatureReviseRule(body.startLine, body.name, body.texts("TARGET").orEmpty())
            },
            RuleSyntax(
                "EXECUTE_DEX",
                mapOf(
                    "SCRIPT" to ValueKind.LINE,
                    "MAIN_CLASS" to ValueKind.LINE,
                    "ENTRANCE" to ValueKind.LINE,
                    "PARAM" to ValueKind.BLOCK,
                    "SMALI_NEEDED" to ValueKind.LINE,
                    "INTERFACE_VERSION" to ValueKind.NUMBER,
                ),
            ) { body, _ ->
                ExecuteDexRule(
                    body.startLine,
                    body.name,
                    script = body.text("SCRIPT"),
                    mainClass = body.text("MAIN_CLASS"),
                    entrance = body.text("ENTRANCE"),
                    param = body.texts("PARAM")?.joinToString("\n"),
                    smaliNeeded = body.flag("SMALI_NEEDED"),
                    interfaceVersion = body.text("INTERFACE_VERSION")?.toInt() ?: ExecuteDexRule.INTERFACE_VERSION,
                )
            },
            RuleSyntax("DUMMY", emptyMap()) { body, _ -> DummyRule(body.startLine, body.name) },
        )

        private val BY_OPENING = ALL.associateBy { it.opening }

        /** The syntax of the rule that [line] opens; null when it isn't the tag of a supported rule. */
        fun openedBy(line: PatchLine): RuleSyntax? = BY_OPENING[line.text]
    }
}
