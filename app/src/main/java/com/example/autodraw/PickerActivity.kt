package com.example.autodraw

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts

/** Transparent activity that opens the gallery and hands the picked image to OverlayService. */
class PickerActivity : ComponentActivity() {

    private val pick = registerForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            OverlayService.instance?.onImagePicked(uri)
        } else {
            OverlayService.instance?.onPickCancelled()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) pick.launch("image/*")
    }
}
