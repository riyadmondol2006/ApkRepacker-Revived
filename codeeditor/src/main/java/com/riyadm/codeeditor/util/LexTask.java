package com.riyadm.codeeditor.util;

import com.riyadm.codeeditor.lang.Language;

import java.util.List;

/**
 * Colors a text in one language. The Lexer calls it on its background
 * thread, again and again with the same object, so a task must not carry
 * anything over from one run to the next.
 */
public abstract class LexTask {
	/**
	 * Set when nobody needs the result of the current run any more. All
	 * editors share the lexer thread, so tokenize() has to check this at least
	 * once per token and return as soon as it is set. The Lexer clears it
	 * before each run.
	 */
	protected volatile boolean abort;

	private final Language _language;

	protected LexTask(Language language) {
		_language = language;
	}

	/** Asks the current run to stop; may be called from any thread */
	public void abort() {
		abort = true;
	}

	/**
	 * Appends the spans of text to out, which is empty. Pair.first is the index
	 * of the last char of a span and Pair.second its type, one of the constants
	 * in Lexer. The ends never decrease and the last one is the last char of
	 * the text: a char without a span would get the color of the next token.
	 */
	protected abstract void tokenize(List<Pair> out, String text);

	public Language getLanguage() {
		return _language;
	}

	/** The name of the language, as the editor shows it */
	public abstract String getLanguageType();
}
