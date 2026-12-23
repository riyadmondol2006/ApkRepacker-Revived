package com.riyadm.codeeditor.util

/** Does what [Lexer] does on its thread. In this package, because only that may call [LexTask.tokenize]. */
fun LexTask.lex(text: String, out: MutableList<Pair> = ArrayList()): List<Pair> {
    abort = false
    tokenize(out, text)
    return out
}
