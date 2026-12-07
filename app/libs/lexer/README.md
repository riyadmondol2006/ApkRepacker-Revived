# lexer.jar

ANTLR 4 lexers and parsers the code editor uses for syntax highlighting and formatting
(`app/src/main/java/com/riyadm/apkrepacker/ide/editor/lexer/`).

- Project: [4455jkjh/Apktool-android](https://github.com/4455jkjh/Apktool-android), package
  `com.a4455jkjh.lexer`, generated with ANTLR 4.7.2 from the grammars in its `antlr4/` folder
  (commit `4c1841a582d1e79cb87d9221f948cf06a63e8384`).
- Runtime: the classes need `org.antlr:antlr4-runtime:4.7.2`, a Maven dependency of the app.
- The jar is kept unmodified. `app/build.gradle` (task `lexerJar`) repackages it at build time
  **without the JSON grammar** (`com/a4455jkjh/lexer/JSON*`), which carried no license. The app
  uses its own JSON grammar instead, written from RFC 8259: `app/src/main/antlr/JSON.g4`.

| Grammar | Origin | License |
|---|---|---|
| Java (`JavaLexer`, `JavaParser`) | antlr/grammars-v4, Terence Parr, Sam Harwell, Ivan Kochurkin | BSD 3-Clause |
| XML (`XMLLexer`, `XMLParser`) | antlr/grammars-v4, Terence Parr | BSD 3-Clause |
| HTML (`HTMLLexer`, `HTMLParser`) | antlr/grammars-v4, Tom Everett | BSD 3-Clause |
| C++14 (`CPP14Lexer`, `CPP14Parser`) | antlr/grammars-v4, Camilo Sanchez | MIT |
| JavaScript (`JavaScriptLexer`, `JavaScriptParser`) | antlr/grammars-v4, Bart Kiers, Ivan Kochurkin and others | MIT |
| CSS3 (`css3Lexer`, `css3Parser`) | antlr/grammars-v4, Tom Everett | MIT |
| Objective-C (`ObjectiveCLexer`) | antlr/grammars-v4, Ivan Kochurkin | MIT |
| Smali (`SmaliLexer`, `SmaliParser`) | 4455jkjh | GPL v2 (the repository's license; no version preference is stated) |
| JSON | *(removed at build time, see above)* | none stated |

The complete license texts and copyright lines are in [`third_party/`](../../../third_party/README.md)
and in the app under About > Licenses & legal notices.

It lives in this sub-folder so the `libs/*.jar` file tree doesn't pick up the unfiltered jar.
