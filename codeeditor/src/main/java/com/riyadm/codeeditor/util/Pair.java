/*
 * Apk Repacker Revived third-party notice:
 * Based on TextWarrior editor view (codeeditor module, via AndroLua+ and Apktool-android), https://sourceforge.net/projects/textwarrior/
 * Copyright notices of that project:
 *   Androlua 1.0 Copyright (C) 2011 by Michal Kottman
 *   Androlua+ 3.0 Copyright (C) 2015-2016 by Nirenr
 * Licensed under the Apache License, Version 2.0, MIT License, GNU General Public License, version 2. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: moved to another package and changed.
 * The changes are recorded in the git history of this repository.
 */
/*
 * Copyright (c) 2013 Tah Wei Hoon.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Apache License Version 2.0,
 * with full text available at http://www.apache.org/licenses/LICENSE-2.0.html
 *
 * This software is provided "as is". Use at your own risk.
 */
package com.riyadm.codeeditor.util;

public final class Pair {
	public int first;
	public int second;

	public Pair(int x, int y){
		first = x;
		second = y;
	}

	public final void setFirst(int value){
		first = value;
	}

	public final void setSecond(int value){
		second = value;
	}

	public final int getFirst() {
		return first;
	}

	public final int getSecond() {
		return second;
	}

	@Override
	public String toString() {
		return "("+first+","+second+")";
	}

}

