/*
 * Apk Repacker Revived third-party notice:
 * Based on AndroidTreeView, https://github.com/bmelnychuk/AndroidTreeView
 * Copyright notices of that project:
 *   Created by Bogdan Melnychuk on 2/10/15.
 *   Copyright (C) 2006 The Android Open Source Project
 *   Revised 5/19/2010 by GORGES
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Any changes made for ApkRepacker and Apk Repacker Revived are recorded in the git history.
 */
package com.unnamed.b.atv.holder;

import android.content.Context;
import android.view.View;
import android.widget.TextView;

import com.unnamed.b.atv.model.TreeNode;

/**
 * Created by Bogdan Melnychuk on 2/11/15.
 */
public class SimpleViewHolder extends TreeNode.BaseNodeViewHolder<Object> {

    public SimpleViewHolder(Context context) {
        super(context);
    }

    @Override
    public View createNodeView(TreeNode node, Object value) {
        final TextView tv = new TextView(context);
        tv.setText(String.valueOf(value));
        return tv;
    }

    @Override
    public void toggle(boolean active) {

    }
}
