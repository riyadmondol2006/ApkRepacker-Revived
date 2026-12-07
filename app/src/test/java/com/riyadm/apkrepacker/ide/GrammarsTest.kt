package com.riyadm.apkrepacker.ide

import com.a4455jkjh.lexer.JavaLexer
import com.a4455jkjh.lexer.SmaliLexer
import com.riyadm.apkrepacker.ide.grammar.JSONLexer
import com.riyadm.apkrepacker.ide.grammar.JSONParser
import org.antlr.v4.runtime.CharStreams
import org.antlr.v4.runtime.CommonTokenStream
import org.antlr.v4.runtime.Lexer
import org.antlr.v4.runtime.Token
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The editor's grammars: the app's own JSON grammar and lexer.jar's lexers on the Maven ANTLR runtime. */
class GrammarsTest {

    private fun types(lexer: Lexer): List<Int> = generateSequence { lexer.nextToken() }.takeWhile { it.type != Token.EOF }.map { it.type }.toList()

    @Test
    fun jsonTokens() {
        val lexer = JSONLexer(CharStreams.fromString("""{"a": [1, -2.5e3, true, null, "x\"yé"]}"""))
        assertEquals(
            listOf(
                JSONLexer.LBRACE, JSONLexer.STRING, JSONLexer.COLON, JSONLexer.LBRACK, JSONLexer.NUMBER, JSONLexer.COMMA,
                JSONLexer.NUMBER, JSONLexer.COMMA, JSONLexer.TRUE, JSONLexer.COMMA, JSONLexer.NULL, JSONLexer.COMMA,
                JSONLexer.STRING, JSONLexer.RBRACK, JSONLexer.RBRACE,
            ),
            types(lexer),
        )
    }

    @Test
    fun jsonParses() {
        val parser = JSONParser(CommonTokenStream(JSONLexer(CharStreams.fromString("""{"k": {"n": [], "o": {}}, "s": "v"}"""))))
        val tree = parser.json()
        assertEquals(0, parser.numberOfSyntaxErrors)
        assertTrue(tree.toStringTree(parser).startsWith("(json (value (obj {"))
    }

    @Test
    fun javaAndSmaliLexersRun() {
        assertTrue(types(JavaLexer(CharStreams.fromString("class A { int x = 1; }"))).size >= 9)
        assertTrue(types(SmaliLexer(CharStreams.fromString(".class public La/B;\n.super Ljava/lang/Object;\n"))).isNotEmpty())
    }
}
