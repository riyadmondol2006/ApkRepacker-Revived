// Generated from app/src/main/antlr/JSON.g4 by ANTLR 4.7.2. Do not edit: change the grammar and regenerate.
package com.riyadm.apkrepacker.ide.grammar;
import org.antlr.v4.runtime.Lexer;
import org.antlr.v4.runtime.CharStream;
import org.antlr.v4.runtime.Token;
import org.antlr.v4.runtime.TokenStream;
import org.antlr.v4.runtime.*;
import org.antlr.v4.runtime.atn.*;
import org.antlr.v4.runtime.dfa.DFA;
import org.antlr.v4.runtime.misc.*;

@SuppressWarnings({"all", "warnings", "unchecked", "unused", "cast"})
public class JSONLexer extends Lexer {
	static { RuntimeMetaData.checkVersion("4.7.2", RuntimeMetaData.VERSION); }

	protected static final DFA[] _decisionToDFA;
	protected static final PredictionContextCache _sharedContextCache =
		new PredictionContextCache();
	public static final int
		LBRACE=1, RBRACE=2, LBRACK=3, RBRACK=4, COMMA=5, COLON=6, TRUE=7, FALSE=8, 
		NULL=9, STRING=10, NUMBER=11, WS=12;
	public static String[] channelNames = {
		"DEFAULT_TOKEN_CHANNEL", "HIDDEN"
	};

	public static String[] modeNames = {
		"DEFAULT_MODE"
	};

	private static String[] makeRuleNames() {
		return new String[] {
			"LBRACE", "RBRACE", "LBRACK", "RBRACK", "COMMA", "COLON", "TRUE", "FALSE", 
			"NULL", "STRING", "NUMBER", "WS", "ESCAPE", "UNESCAPED", "DIGIT", "HEXDIG"
		};
	}
	public static final String[] ruleNames = makeRuleNames();

	private static String[] makeLiteralNames() {
		return new String[] {
			null, "'{'", "'}'", "'['", "']'", "','", "':'", "'true'", "'false'", 
			"'null'"
		};
	}
	private static final String[] _LITERAL_NAMES = makeLiteralNames();
	private static String[] makeSymbolicNames() {
		return new String[] {
			null, "LBRACE", "RBRACE", "LBRACK", "RBRACK", "COMMA", "COLON", "TRUE", 
			"FALSE", "NULL", "STRING", "NUMBER", "WS"
		};
	}
	private static final String[] _SYMBOLIC_NAMES = makeSymbolicNames();
	public static final Vocabulary VOCABULARY = new VocabularyImpl(_LITERAL_NAMES, _SYMBOLIC_NAMES);

	/**
	 * @deprecated Use {@link #VOCABULARY} instead.
	 */
	@Deprecated
	public static final String[] tokenNames;
	static {
		tokenNames = new String[_SYMBOLIC_NAMES.length];
		for (int i = 0; i < tokenNames.length; i++) {
			tokenNames[i] = VOCABULARY.getLiteralName(i);
			if (tokenNames[i] == null) {
				tokenNames[i] = VOCABULARY.getSymbolicName(i);
			}

			if (tokenNames[i] == null) {
				tokenNames[i] = "<INVALID>";
			}
		}
	}

	@Override
	@Deprecated
	public String[] getTokenNames() {
		return tokenNames;
	}

	@Override

	public Vocabulary getVocabulary() {
		return VOCABULARY;
	}


	public JSONLexer(CharStream input) {
		super(input);
		_interp = new LexerATNSimulator(this,_ATN,_decisionToDFA,_sharedContextCache);
	}

	@Override
	public String getGrammarFileName() { return "JSON.g4"; }

	@Override
	public String[] getRuleNames() { return ruleNames; }

	@Override
	public String getSerializedATN() { return _serializedATN; }

	@Override
	public String[] getChannelNames() { return channelNames; }

	@Override
	public String[] getModeNames() { return modeNames; }

	@Override
	public ATN getATN() { return _ATN; }

	public static final String _serializedATN =
		"\3\u608b\ua72a\u8133\ub9ed\u417c\u3be7\u7786\u5964\2\16\u0080\b\1\4\2"+
		"\t\2\4\3\t\3\4\4\t\4\4\5\t\5\4\6\t\6\4\7\t\7\4\b\t\b\4\t\t\t\4\n\t\n\4"+
		"\13\t\13\4\f\t\f\4\r\t\r\4\16\t\16\4\17\t\17\4\20\t\20\4\21\t\21\3\2\3"+
		"\2\3\3\3\3\3\4\3\4\3\5\3\5\3\6\3\6\3\7\3\7\3\b\3\b\3\b\3\b\3\b\3\t\3\t"+
		"\3\t\3\t\3\t\3\t\3\n\3\n\3\n\3\n\3\n\3\13\3\13\3\13\7\13C\n\13\f\13\16"+
		"\13F\13\13\3\13\3\13\3\f\5\fK\n\f\3\f\3\f\3\f\7\fP\n\f\f\f\16\fS\13\f"+
		"\5\fU\n\f\3\f\3\f\6\fY\n\f\r\f\16\fZ\5\f]\n\f\3\f\3\f\5\fa\n\f\3\f\6\f"+
		"d\n\f\r\f\16\fe\5\fh\n\f\3\r\6\rk\n\r\r\r\16\rl\3\r\3\r\3\16\3\16\3\16"+
		"\3\16\3\16\3\16\3\16\3\16\5\16y\n\16\3\17\3\17\3\20\3\20\3\21\3\21\2\2"+
		"\22\3\3\5\4\7\5\t\6\13\7\r\b\17\t\21\n\23\13\25\f\27\r\31\16\33\2\35\2"+
		"\37\2!\2\3\2\n\3\2\63;\4\2GGgg\4\2--//\5\2\13\f\17\17\"\"\n\2$$\61\61"+
		"^^ddhhppttvv\5\2\2!$$^^\3\2\62;\5\2\62;CHch\2\u0087\2\3\3\2\2\2\2\5\3"+
		"\2\2\2\2\7\3\2\2\2\2\t\3\2\2\2\2\13\3\2\2\2\2\r\3\2\2\2\2\17\3\2\2\2\2"+
		"\21\3\2\2\2\2\23\3\2\2\2\2\25\3\2\2\2\2\27\3\2\2\2\2\31\3\2\2\2\3#\3\2"+
		"\2\2\5%\3\2\2\2\7\'\3\2\2\2\t)\3\2\2\2\13+\3\2\2\2\r-\3\2\2\2\17/\3\2"+
		"\2\2\21\64\3\2\2\2\23:\3\2\2\2\25?\3\2\2\2\27J\3\2\2\2\31j\3\2\2\2\33"+
		"p\3\2\2\2\35z\3\2\2\2\37|\3\2\2\2!~\3\2\2\2#$\7}\2\2$\4\3\2\2\2%&\7\177"+
		"\2\2&\6\3\2\2\2\'(\7]\2\2(\b\3\2\2\2)*\7_\2\2*\n\3\2\2\2+,\7.\2\2,\f\3"+
		"\2\2\2-.\7<\2\2.\16\3\2\2\2/\60\7v\2\2\60\61\7t\2\2\61\62\7w\2\2\62\63"+
		"\7g\2\2\63\20\3\2\2\2\64\65\7h\2\2\65\66\7c\2\2\66\67\7n\2\2\678\7u\2"+
		"\289\7g\2\29\22\3\2\2\2:;\7p\2\2;<\7w\2\2<=\7n\2\2=>\7n\2\2>\24\3\2\2"+
		"\2?D\7$\2\2@C\5\33\16\2AC\5\35\17\2B@\3\2\2\2BA\3\2\2\2CF\3\2\2\2DB\3"+
		"\2\2\2DE\3\2\2\2EG\3\2\2\2FD\3\2\2\2GH\7$\2\2H\26\3\2\2\2IK\7/\2\2JI\3"+
		"\2\2\2JK\3\2\2\2KT\3\2\2\2LU\7\62\2\2MQ\t\2\2\2NP\5\37\20\2ON\3\2\2\2"+
		"PS\3\2\2\2QO\3\2\2\2QR\3\2\2\2RU\3\2\2\2SQ\3\2\2\2TL\3\2\2\2TM\3\2\2\2"+
		"U\\\3\2\2\2VX\7\60\2\2WY\5\37\20\2XW\3\2\2\2YZ\3\2\2\2ZX\3\2\2\2Z[\3\2"+
		"\2\2[]\3\2\2\2\\V\3\2\2\2\\]\3\2\2\2]g\3\2\2\2^`\t\3\2\2_a\t\4\2\2`_\3"+
		"\2\2\2`a\3\2\2\2ac\3\2\2\2bd\5\37\20\2cb\3\2\2\2de\3\2\2\2ec\3\2\2\2e"+
		"f\3\2\2\2fh\3\2\2\2g^\3\2\2\2gh\3\2\2\2h\30\3\2\2\2ik\t\5\2\2ji\3\2\2"+
		"\2kl\3\2\2\2lj\3\2\2\2lm\3\2\2\2mn\3\2\2\2no\b\r\2\2o\32\3\2\2\2px\7^"+
		"\2\2qy\t\6\2\2rs\7w\2\2st\5!\21\2tu\5!\21\2uv\5!\21\2vw\5!\21\2wy\3\2"+
		"\2\2xq\3\2\2\2xr\3\2\2\2y\34\3\2\2\2z{\n\7\2\2{\36\3\2\2\2|}\t\b\2\2}"+
		" \3\2\2\2~\177\t\t\2\2\177\"\3\2\2\2\17\2BDJQTZ\\`eglx\3\b\2\2";
	public static final ATN _ATN =
		new ATNDeserializer().deserialize(_serializedATN.toCharArray());
	static {
		_decisionToDFA = new DFA[_ATN.getNumberOfDecisions()];
		for (int i = 0; i < _ATN.getNumberOfDecisions(); i++) {
			_decisionToDFA[i] = new DFA(_ATN.getDecisionState(i), i);
		}
	}
}