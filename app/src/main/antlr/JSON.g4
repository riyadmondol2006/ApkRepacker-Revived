/*
 * JSON as specified by RFC 8259 (https://www.rfc-editor.org/rfc/rfc8259), for the code editor's
 * syntax highlighting and formatting (ide/editor/lexer/JsonLexTask.kt).
 *
 * Copyright (C) 2026 riyadmondol2006
 * Part of Apk Repacker Revived, licensed under the GNU General Public License version 3
 * (LICENSE.md). This grammar replaces the JSON grammar of the prebuilt lexer.jar, which carried no
 * license. The Java sources in app/src/main/java/com/riyadm/apkrepacker/ide/grammar/ are
 * generated from it with ANTLR 4.7.2 (the version of the antlr4-runtime the app uses):
 *
 *   java -jar antlr4-4.7.2-complete.jar -no-listener -no-visitor \
 *        -package com.riyadm.apkrepacker.ide.grammar -o <out> JSON.g4
 */
grammar JSON;

// RFC 8259, section 2: JSON-text = ws value ws
json
    : value
    ;

value
    : obj
    | array
    | STRING
    | NUMBER
    | TRUE
    | FALSE
    | NULL
    ;

// Section 4: object = begin-object [ member *( value-separator member ) ] end-object
obj
    : LBRACE (pair (COMMA pair)*)? RBRACE
    ;

pair
    : STRING COLON value
    ;

// Section 5: array = begin-array [ value *( value-separator value ) ] end-array
array
    : LBRACK (value (COMMA value)*)? RBRACK
    ;

LBRACE : '{' ;
RBRACE : '}' ;
LBRACK : '[' ;
RBRACK : ']' ;
COMMA  : ',' ;
COLON  : ':' ;

// Section 3: literal names
TRUE  : 'true' ;
FALSE : 'false' ;
NULL  : 'null' ;

// Section 7: quotation-mark *char quotation-mark; control characters must be escaped
STRING
    : '"' (ESCAPE | UNESCAPED)* '"'
    ;

// Section 6: [ minus ] int [ frac ] [ exp ]
NUMBER
    : '-'? ('0' | [1-9] DIGIT*) ('.' DIGIT+)? ([eE] [+-]? DIGIT+)?
    ;

// Section 2: insignificant whitespace
WS
    : [ \t\n\r]+ -> skip
    ;

fragment ESCAPE
    : '\\' (["\\/bfnrt] | 'u' HEXDIG HEXDIG HEXDIG HEXDIG)
    ;

fragment UNESCAPED
    : ~["\\\u0000-\u001F]
    ;

fragment DIGIT
    : [0-9]
    ;

fragment HEXDIG
    : [0-9a-fA-F]
    ;
