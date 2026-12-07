/*
 * Apk Repacker Revived third-party notice:
 * Based on ModPE IDE (Light Team Software) fast scroller, https://github.com/massivemadness/Squircle-CE
 * Licensed under the GNU General Public License, version 3 or later. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: moved to another package and adapted to this editor view.
 * The changes are recorded in the git history of this repository.
 */
/*
 * Copyright (C) 2018 Light Team Software
 *
 * This file is part of ModPE IDE.
 *
 * ModPE IDE is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * ModPE IDE is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package com.riyadm.codeeditor.common;

public interface OnScrollChangedListener {
    void onScrollChanged(int x, int y, int oldx, int oldy);
}
