package com.riyadm.apkrepacker.ide.editor.lexer

import com.riyadm.codeeditor.util.LexTask

/** One text with the colours it should get. The id starts with a letter for the language. */
internal class ColouringCase(val title: String, val text: String, val want: String) {

    fun createTask(): LexTask = when (val language = title.takeWhile { it.isUpperCase() }) {
        "S" -> SmaliLexTask()
        "J" -> JavaLexTask()
        "C" -> CppLexTask()
        "JS" -> JavascriptLexTask()
        "CS" -> CssLexTask()
        "X" -> XmlLexTask()
        "H" -> HtmlLexTask()
        "N" -> JsonLexTask()
        else -> error("No language $language")
    }

    override fun toString() = title

    companion object {
        /**
         * Reads cases that are separated by empty lines. `want` has one letter for each UTF-16 unit of `src`,
         * see [TYPE_LETTERS], or a dot for whitespace of any type.
         */
        fun parse(cases: String): List<ColouringCase> = cases.trim().split("\n\n").map { case ->
            val lines = case.lines()
            fun part(prefix: String) = lines.filter { it.startsWith(prefix) }.joinToString("\n") { it.removePrefix(prefix) }
            ColouringCase(lines.first(), part("src  "), part("want "))
        }
    }
}

/** Index is the type in [com.riyadm.codeeditor.util.Lexer]: NORMAL, KEYWORD, OPERATOR, NAME, LITERAL, COMMENT, ... */
internal const val TYPE_LETTERS = "NKOILCSPT?E"

internal val SPECIFIED_CASES = ColouringCase.parse(
    $$"""
S1 smali method header
src  .method public constructor <init>([IJLa/B;)V  # hi
want PPPPPPP.KKKKKK.KKKKKKKKKKK.NNNNNNSTTTTTTTTST..CCCC

S2 range invoke, member reference
src      invoke-virtual/range {p0 .. p1}, La/B;->f(IJ)[Ljava/lang/String;
want ....KKKKKKKKKKKKKKKKKKKK.SOO.OO.OOSO.TTTTTOONSTTSTTTTTTTTTTTTTTTTTTT

S3 label definition and use
src      :goto_0
want ....OOOOOOO
src      if-eqz v0, :goto_0
want ....KKKKKK.OOO.OOOOOOO

S4 field with a value; the type after `:` is not a label
src  .field private static x:I = 0x1f
want PPPPPP.KKKKKKK.KKKKKK.NOT.O.LLLL

S5 string escapes
src      const-string v0, "a\u0041\n"
want ....KKKKKKKKKKKK.OOO.LLLLLLLLLLL
src      return-void
want ....KKKKKKKKKKK

S6 unterminated string: the next line is not affected
src      const-string v0, "open
want ....KKKKKKKKKKKK.OOO.LLLLL
src      return-void
want ....KKKKKKKKKKK

S7 member names that look like a type or an opcode
src      iget v0, p0, La;->I:I
want ....KKKK.OOO.OOO.TTTOONOT
src      invoke-static {}, La;->move()V
want ....KKKKKKKKKKKKK.SSO.TTTOONNNNSST

S8 unknown directive and stray characters
src  .foo v0 ??
want EEEE.OO.EE

S9 annotation
src  .annotation system Ldalvik/annotation/Signature;
want PPPPPPPPPPP.KKKKKK.TTTTTTTTTTTTTTTTTTTTTTTTTTTTT
src      value = { "x", 1.5f, true, null }
want ....NNNNN.O.S.LLLO.LLLLO.LLLLO.LLLL.S
src  .end annotation
want PPPPPPPPPPPPPPP

S10 catch range
src  .catch Ljava/lang/Exception; {:a .. :b} :c
want PPPPPP.TTTTTTTTTTTTTTTTTTTTT.SOO.OO.OOS.OO

S11 positions count UTF-16 units: the emoji is two units
src      const-string v0, "😀" # é
want ....KKKKKKKKKKKK.OOO.LLLL.CCC
src      return-void
want ....KKKKKKKKKKK

J1 Java package and imports
src  package a.b;
want KKKKKKK.PSPS
src  import static java.util.*;
want KKKKKK.KKKKKK.PPPPSPPPPSPS

J2 Java member
src  @Override public int f() { return 0x1F; } // hi
want OIIIIIIII.KKKKKK.TTT.ISS.S.KKKKKK.LLLLS.S.CCCCC

J3 Java operators and literals
src  String s = "a\t" + 'x';
want IIIIII.I.O.LLLLL.O.LLLS
src  boolean b = x -> y; A::f;
want TTTTTTT.I.O.I.OO.IS.IOOIS

J4 unterminated comment runs to the end of the text
src  int a; /* open
want TTT.IS.CCCCCCC
src  int b;
want CCCCCC

J5 unterminated string stops at the line end
src  String t = "open
want IIIIII.I.O.LLLLL
src  int y;
want TTT.IS

J6 an import without `;` ends at the line end
src  import java.util
want KKKKKK.PPPPSPPPP
src  class A {}
want KKKKK.I.SS

J7 a character Java does not know
src  int a # b;
want TTT.I.E.IS

C1 C++ directive, comments, types
src  #include <a.h>
want PPPPPPPPPPPPPP
src  int x = 0x1F; // hi
want TTT.N.O.LLLLS.CCCCC
src  void f(char* s) { /* c */ return; }
want TTTT.NSTTTTO.NS.S.CCCCCCC.KKKKKKS.S

C2 multi-line macro, then operators
src  #define A \
want PPPPPPPPPPP
src    2
want PPP
src  a >>= b->c::d;
want N.OOO.NOONOONS

JS1 regular expression, template string
src  let r = /ab+c/gi;
want KKK.N.O.LLLLLLLLS
src  const t = `x ${y} z`;
want KKKKK.N.O.LLLLLLLLLLS

JS2 division is not a regular expression
src  var q = a / b / c;
want KKK.N.O.N.O.N.O.NS

JS3 arrow, comparison, conditional
src  x => x === null ? 1 : "a" // c
want N.OO.N.OOO.LLLL.O.L.O.LLL.CCCC

JS4 unterminated string
src  f("open
want NSLLLLL
src  return 1;
want KKKKKK.LS

CS1 CSS rule and function
src  a { color: #fff; width:calc(10px + 5%) }
want N.S.NNNNNS.LLLLS.NNNNNSPPPPPLLLL.O.LLS.S

CS2 media query
src  @media only screen and (max-width: 5px) {
want KKKKKK.KKKK.NNNNNN.KKK.SNNNNNNNNNS.LLLS.S

CS3 attribute selector, `:not(`, `!important`
src  a[href^="x"]:not(.b) {top:0!important}
want NSNNNNOOLLLSKKKKKSNS.SNNNSLKKKKKKKKKKS

X1 XML declaration, DOCTYPE, comment
src  <?xml version="1.0"?>
want PPPPPPPPPPPPPPPPPPPPP
src  <!DOCTYPE a>
want PPPPPPPPPPPP
src  <!-- c --><b/>
want CCCCCCCCCCSKSS

X2 XML element
src  <a xmlns:x="u" b='c'>t &amp; u</a>
want SK.TTTTTTTOLLL.TOLLLSNNNNNNNNNSSKS

X3 unterminated attribute value: recovers on the next line
src  <a b="open>
want SK.TOLLLLLL
src  <c/>
want SKSS

X4 stray `<` and `&` in text; CDATA
src  <a>x < 3 & y<![CDATA[ <b> ]]></a>
want SKSNNNNNNNNNNNNNNNNNNNNNNNNNNSSKS

X5 unclosed declaration ends at the end of the text
src  <?xml version="1.0"
want PPPPPPPPPPPPPPPPPPP

H1 HTML: attribute without value, unquoted value
src  <!DOCTYPE html><input disabled value=5>
want PPPPPPPPPPPPPPPSKKKKK.TTTTTTTT.TTTTTOLS

H2 HTML: script content is not markup
src  <script>if (a<b) {}</script>
want SKKKKKKSNNNNNNNNNNNSSKKKKKKS

N1 JSON keys at every depth
src  {"a": [1, "b", true], "c": {"d": null}}
want SKKKS.SLS.LLLS.LLLLSS.KKKS.SKKKS.LLLLSS

N2 JSON strings after a nested array are not keys
src  [["x"], "y"]
want SSLLLSS.LLLS

N3 JSON unterminated key, unknown word
src  {"a: 1
want SKKKKK
src  "b": tru}
want KKKS.EEES
""",
)

/** What the specification describes without giving a case for it, and decisions made while writing the scanners. */
internal val MORE_CASES = ColouringCase.parse(
    $$"""
S20 any name is possible for a member: numbers, spaces in backquotes, labels and literals
src  .field public 1:I
want PPPPPP.KKKKKK.NOT
src  .method public v0(II)V
want PPPPPPP.KKKKKK.NNSTTST
src      sget-object v0, La;->`a b`:[[La;
want ....KKKKKKKKKKK.OOO.TTTOONNNNNOTTTTT
src      goto :1f
want ....KKKK.OOO

S21 annotation elements can have the name of a keyword or a type
src      I = 1
want ....N.O.L
src      public = "x"
want ....NNNNNN.O.LLL

S22 directives of two words, and one that does not exist
src  .restart local v0
want PPPPPPPPPPPPPP.OO
src  .end sparse-switch
want PPPPPPPPPPPPPPPPPP
src  .end  method
want EEEE..NNNNNN
src  .end foo
want EEEE.NNN

S23 numbers
src  -1 0x1fL 1.5f -0x1t 1e5 .5 NaN -Infinityf 1abc
want LL.LLLLL.LLLL.LLLLL.LLL.LL.LLL.LLLLLLLLLL.NNNN

S24 chars, bad escapes, an unfinished escape
src  'a' '\'' '\u0041' '' 'ab'
want LLL.LLLL.LLLLLLLL.EE.EEEE
src  "a\x" "a\u00" "ok"
want EEEEE.EEEEEEE.LLLL
src  "a\
want LLL
src  nop
want KKK

S25 call site with a prototype and arguments, odd instruction names
src  invoke-custom {v0}, call_0("run", (I)V, "x", 1)@La;->b(ZLa;[J)V
want KKKKKKKKKKKKK.SOOSO.NNNNNNSLLLLLO.STSTO.LLLO.LSOTTTOONSTTTTTTST
src  const/high16 v0, 0x1
want KKKKKKKKKKKK.OOO.LLL
src  move/x
want KKKKEN

S26 unfinished types are errors where only a type can stand
src  .field x:Ljava/lang
want PPPPPP.NOEEEEEEEEEE
src  .method f(Ljava/lang)V
want PPPPPPP.NSEEEEEEEEEEST

S27 switch cases and a debug name
src      0x1 -> :sswitch_0
want ....LLL.OO.OOOOOOOOOO
src  .local v0, "a":I, "b"
want PPPPPP.OOO.LLLOTO.LLL

S28 a method reference that is being typed does not reach into the next line
src      invoke-static {}, La;->
want ....KKKKKKKKKKKKK.SSO.TTTOO
src      move v0, v1
want ....KKKK.OOO.OO

J21 numbers, varargs, wildcard
src  1_000L 0x1.8p-3 1e-5f .5 f(int... a) List<?>
want LLLLLL.LLLLLLLL.LLLLL.LL.ISTTTOOO.IS.IIIIOOO

J22 comments between and in names
src  import a./*x*/b; int $a_1, ä;
want KKKKKK.PSCCCCCPS.TTT.IIIIS.IS

J23 an escaped quote, a char that is not closed
src  "a\"b" + 'c
want LLLLLL.O.LL
src  return
want KKKKKK

C20 only a # at the start of a line is a directive
src    /* c */ #if A // b
want ..CCCCCCC.PPPPPPPPPP
src  a # b
want N.E.N

C21 a comment that a directive leaves open
src  #define A "/*" /* x
want PPPPPPPPPPPPPPPPPPP
src  y */ int
want CCCC.TTT

C22 prefixes, suffixes, raw strings
src  u8"x"s L'c' 1'000ull 1.5_km 0x1p+3
want LLLLLL.LLLL.LLLLLLLL.LLLLLL.LLLLLL
src  R"x(a"b
want LLLLLLL
src  )")x" b
want LLLLL.N

C23 a string goes on after a backslash at the line end
src  "a\
want LLL
src  b" c
want LL.N

C24 member pointers, variadics
src  a.*b a->*b f(...) a.b
want NOON.NOOON.NSOOOS.NSN

JS20 template strings inside of a template string, and braces in one
src  `a ${ {b: `}`, c: /`/} } ` + d
want LLLLLLLLLLLLLLLLLLLLLLLLLL.O.N

JS21 where a regular expression can start
src  return /[/"]/g; (a) / b / c++ / 2; this / 1 / d
want KKKKKK.LLLLLLLS.SNS.O.N.O.NOO.O.LS.KKKK.O.L.O.N

JS22 calls on numbers
src  1.5.toFixed(0) 1..x 0xF.y 10n 1e-3
want LLLONNNNNNNSLS.LLON.LLLON.LLL.LLLL

JS23 HTML comment, private member, decorator
src  <!-- a --> this.#b @c
want CCCCCCCCCC.KKKKONN.EN

JS24 an unterminated regular expression ends with the line
src  a = /b
want N.O.LL
src  let c
want KKK.N

CS20 names that contain keywords, hyphens and escapes
src  .to > .sm\:to, #to, [from] { --not: -5px }
want SNN.O.SNNNNNNS.LLLS.SNNNNS.S.NNNNNS.OLLL.S
src  from { u: URL( a"b ) } TO {}
want KKKK.S.NS.LLLLLLLLLL.S.KK.SS

CS21 at-rules, units, unicode ranges
src  @import url("a)b") print; @supports not (a:b) {}
want KKKKKKK.LLLLLLLLLL.NNNNNS.KKKKKKKKK.KKK.SNSNS.SS
src  a:nth-child(2n+1) { x: U+0025-00FF, u+4 1e3px 3em 100% }
want NSPPPPPPPPPPLLOLS.S.NS.LLLLLLLLLLLS.NOL.LLLLL.LLL.LLLL.S

CS22 unterminated string and url, unknown chars
src  a { b: "c
want N.S.NS.LL
src  d: url(x
want NS.LLLLL
src  ; e: ! important ?
want S.NS.KKKKKKKKKKK.E

X20 DOCTYPE with declarations of its own
src  <!DOCTYPE a [ <!ENTITY b ">"> <!-- ]> --> ]><a/>
want PPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPPSKSS

X21 what XML does not allow in a tag
src  <a b=5 / c="1"2 =d/><a <b></>
want SK.TOE.E.TOLLLE.OESSSK.SKSSSS

X22 values with line breaks, the other quote, spaces around the =
src  <a b = "1'
want SK.T.O.LLL
src  2" c/>
want LL.TSS

X23 unknown declaration, instruction that is not closed
src  a <! b <?c d
want N.EE.N.PPPPP

H20 HTML attributes
src  <A @click="if (a<b) c()" data-x=/y/z? [d]>
want SK.TTTTTTOLLLLLLLLLLLLLL.TTTTTTOLLLLL.TTTS

H21 a value can have line breaks, but one that is not closed on its line ends before a tag
src  <a b="x
want SK.TOLL
src  y" c="x <d
want LL.TOLL.SK
src  <e>"
want SKSN

H22 script and style ignore case, and only their own end tag counts
src  <STYLE x=1>a</b></styles></style ><script>
want SKKKKK.TOLSNNNNNNNNNNNNNNSSKKKKK.SSKKKKKKS
src  <a>
want NNN

N20 brackets that do not match, keys after nested objects
src  {"a": {"b": 1]}, "c": [}, "d"]}
want SKKKS.SKKKS.LSSS.KKKS.SSS.LLLSS

N21 what is not JSON
src  {'a:': -1.5e+3, b: .5} // "c": 1
want SEEEES.LLLLLLLS.ES.ELS.EEEEEEEEE
src  /* { */ [nulls, 0x1]
want EEEEEEE.SEEEEES.LEES
""",
) + ColouringCase(
    "J20 text block, which a raw string cannot contain",
    "String s = \"\"\"\n  a \"b\" \\\"\"\"\n  \"\"\"; int i;",
    "IIIIII.I.O.LLL\nLLLLLLLLLLLL\nLLLLLS.TTT.IS",
)
