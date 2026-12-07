/*
 * Apk Repacker Revived third-party notice:
 * Based on TextWarrior editor view (codeeditor module, via AndroLua+ and Apktool-android), https://sourceforge.net/projects/textwarrior/
 * Copyright notices of that project:
 *   Copyright (c) 2011 Tah Wei Hoon.
 *   Copyright (c) 2013 Tah Wei Hoon.
 *   Androlua 1.0 Copyright (C) 2011 by Michal Kottman
 *   Androlua+ 3.0 Copyright (C) 2015-2016 by Nirenr
 * Licensed under the Apache License, Version 2.0, MIT License, GNU General Public License, version 2. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: moved to another package and changed.
 * The changes are recorded in the git history of this repository.
 */
package com.riyadm.codeeditor.util;

import com.riyadm.codeeditor.lang.LanguageNonProg;

import java.util.List;

public class NonProgLexTask extends LexTask {

	@Override
	protected void tokenize(List<Pair> _tokens, String text) {
		_tokens.add(new Pair(0, Lexer.NAME));
	}

	@Override
	public String getLanguageType() {
		return "None";
	}

	public static NonProgLexTask instance = new NonProgLexTask();
	private NonProgLexTask() {
		super(LanguageNonProg.getInstance());
	}

}
