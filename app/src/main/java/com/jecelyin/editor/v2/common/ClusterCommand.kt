/*
 * Apk Repacker Revived third-party notice:
 * Based on 920 Text Editor (com.jecelyin editor and common code), https://github.com/jecelyin/920-text-editor-v2
 * Copyright notices of that project:
 *   Copyright (C) 2016 Jecelyin Peng <jecelyin@gmail.com>
 *   Copyright 2018 Mr Duy
 * Licensed under the Apache License, Version 2.0. The complete license texts are in
 * third_party/licenses/ and in the app under About > Licenses & legal notices.
 * Changed for ApkRepacker and Apk Repacker Revived: converted to Kotlin (most files) and changed.
 * The changes are recorded in the git history of this repository.
 */
package com.jecelyin.editor.v2.common

import com.riyadm.apkrepacker.ide.editor.EditorDelegate

class ClusterCommand(private val buffer: ArrayList<EditorDelegate>?) {
    private var command: Command? = null

    fun setCommand(command: Command?) {
        this.command = command
    }

    fun doNextCommand() {
        if (buffer == null || buffer.size == 0) {
            return
        }
        val editorFragment = buffer.removeAt(0)
        if (!editorFragment.doCommand(command)) {
            doNextCommand()
        }
    }
}
