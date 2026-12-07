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

import com.riyadm.codeeditor.lang.Language;

import java.util.List;

public abstract class LexTask {
    protected final Language language;
    /**
     * Set by another thread to stop the scan immediately; tokenize() loops
     * check it on every token
     */
    protected volatile boolean abort;

    public LexTask(Language language) {
        this.language = language;
        abort = false;
    }

    public void abort() {
        abort = true;
    }

    public int format(IndentStringBuilder sb, CharSequence input, int width, int curPos) {
        sb.append(input);
        return curPos;
    }

    public boolean canFormat() {
        return false;
    }

    public Selection expandSelection(String text, int oldStart, int oldEnd) {
        return new Selection(0, text.length() - 1);
    }

    /**
     * Fills _tokens with Pairs, where Pair.first is the end position
     * (inclusive) of the token, in increasing order, and Pair.second is the
     * type of the token. Runs on the lexer thread and should return early
     * once abort is set.
     */
    protected abstract void tokenize(List<Pair> _tokens, String text);

    public final Language getLanguage() {
        return language;
    }

    public abstract String getLanguageType();


    public static class Selection {
        public final int start, len;

        public Selection(int start, int end) {
            this.start = start;
            this.len = end - start;
        }
    }
}
