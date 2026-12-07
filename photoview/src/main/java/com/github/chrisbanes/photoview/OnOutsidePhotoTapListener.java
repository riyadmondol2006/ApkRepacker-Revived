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

import android.widget.ImageView;

/**
 * Callback when the user tapped outside of the photo
 */
public interface OnOutsidePhotoTapListener {

    /**
     * The outside of the photo has been tapped
     */
    void onOutsidePhotoTap(ImageView imageView);
}
