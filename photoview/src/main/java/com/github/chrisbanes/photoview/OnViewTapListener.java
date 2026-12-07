/*
 * Apk Repacker Revived third-party notice:
 * Based on PhotoView (Chris Banes), https://github.com/chrisbanes/PhotoView
 * Copyright notices of that project:
 *   Copyright 2011, 2012 Chris Banes.
 *   Copyright 2018 Chris Banes
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Any changes made for ApkRepacker and Apk Repacker Revived are recorded in the git history.
 */
package com.github.chrisbanes.photoview;

import android.view.View;

public interface OnViewTapListener {

    /**
     * A callback to receive where the user taps on a ImageView. You will receive a callback if
     * the user taps anywhere on the view, tapping on 'whitespace' will not be ignored.
     *
     * @param view - View the user tapped.
     * @param x    - where the user tapped from the left of the View.
     * @param y    - where the user tapped from the top of the View.
     */
    void onViewTap(View view, float x, float y);
}
