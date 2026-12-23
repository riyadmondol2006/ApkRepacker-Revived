package com.riyadm.apkrepacker.task

import com.riyadm.apkrepacker.R
import com.riyadm.apkrepacker.activity.TextEditorActivity
import com.riyadm.apkrepacker.task.base.CoroutinesAsyncTask
import com.riyadm.apkrepacker.utils.Smali2Java
import com.riyadm.apkrepacker.utils.common.DLog
import java.io.File

class Smali2JavaTask(private val editorActivity: TextEditorActivity) : CoroutinesAsyncTask<File, CharSequence, Boolean>() {
    private var javaCode: String? = null
    private var smali: File? = null

    override fun onPostExecute(result: Boolean?) {
        super.onPostExecute(result)
        editorActivity.openJavaText(javaCode, smali?.name)
        if (result != true) editorActivity.showTaskMessage(R.string.toast_error_decompile_smali_to_java)
    }

    override fun doInBackground(vararg params: File?): Boolean {
        var success = true
        for (file in params) {
            if (!process(file))
                success = false
        }
        return success
    }

    private fun process(smali: File?): Boolean {
        try {
            this.smali = smali
            javaCode = Smali2Java.translate(smali)
            return true
        } catch (e: Exception) {
            DLog.e("Smali2JavaTask", e)
        }
        return false
    }
}
