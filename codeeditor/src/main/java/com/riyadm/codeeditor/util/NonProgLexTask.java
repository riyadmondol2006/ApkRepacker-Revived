package com.riyadm.codeeditor.util;

import com.riyadm.codeeditor.lang.LanguageNonProg;

import java.util.List;

/** Plain text. It keeps no state, so all editors share one instance. */
public class NonProgLexTask extends LexTask {
	public static final NonProgLexTask instance = new NonProgLexTask();

	private NonProgLexTask() {
		super(LanguageNonProg.getInstance());
	}

	@Override
	protected void tokenize(List<Pair> out, String text) {
		if (!text.isEmpty()) {
			out.add(new Pair(text.length() - 1, Lexer.NORMAL));
		}
	}

	@Override
	public String getLanguageType() {
		return "None";
	}
}
