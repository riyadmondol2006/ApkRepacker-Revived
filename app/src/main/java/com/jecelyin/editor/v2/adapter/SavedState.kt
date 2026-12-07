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
package com.jecelyin.editor.v2.adapter

import android.os.Parcel
import android.os.Parcelable
import com.riyadm.apkrepacker.ide.editor.EditorDelegate

class SavedState : Parcelable {

    @JvmField
    var states: Array<EditorDelegate.SavedState?>? = null

    constructor()

    constructor(`in`: Parcel) {
//            states = in.readParcelableArray();
        states = `in`.createTypedArray(EditorDelegate.SavedState.CREATOR)
    }

    override fun describeContents(): Int {
        return 0
    }

    override fun writeToParcel(dest: Parcel, flags: Int) {
        dest.writeParcelableArray(states, flags)
    }

    companion object {
        @JvmField
        val CREATOR: Parcelable.Creator<SavedState> = object : Parcelable.Creator<SavedState> {
            override fun createFromParcel(`in`: Parcel): SavedState {
                return SavedState(`in`)
            }

            override fun newArray(size: Int): Array<SavedState?> {
                return arrayOfNulls(size)
            }
        }
    }
}
