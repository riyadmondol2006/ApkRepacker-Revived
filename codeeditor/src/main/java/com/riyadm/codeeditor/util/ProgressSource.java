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
 * Copyright (c) 2011 Tah Wei Hoon.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the Apache License Version 2.0,
 * with full text available at http://www.apache.org/licenses/LICENSE-2.0.html
 *
 * This software is provided "as is". Use at your own risk.
 */
package com.riyadm.codeeditor.util;

/**
 * Represents tasks that carry out long computations
 */
public interface ProgressSource {
	/** Minimum progress value */
	public abstract int getMin();
	/** Maximum progress value */
	public abstract int getMax();
	/** Current progress value */
	public abstract int getCurrent();

	/** Whether computation is done */
	public abstract boolean isDone();
	/** Aborts computation */
	public abstract void forceStop();
	/** Registers observers that will be informed of changes to the progress state */
	public abstract void registerObserver(ProgressObserver obsv);
	/** Removes all attached observers */
	public abstract void removeObservers();

	/* Nature of computation tasks */
	static final public int NONE = 0;
	static final public int READ = 1;
	static final public int WRITE = 2;
	static final public int FIND = 4;
	static final public int FIND_BACKWARDS = 8;
	static final public int REPLACE_ALL = 16;
	static final public int ANALYZE_TEXT = 32;
	
	/* Error codes */
	static final public int ERROR_UNKNOWN = 0;
	static final public int ERROR_OUT_OF_MEMORY = 1;
	static final public int ERROR_INDEX_OUT_OF_RANGE = 2;
}
