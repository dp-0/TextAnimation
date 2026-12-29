package com.example.textanimation.render

import android.graphics.Bitmap
import android.graphics.BitmapFactory

/**
 * Decodes the stored background pictures. Only the last one is kept, because a clip uses one picture
 * for every frame and decoding it again per frame would be slow.
 */
object BackgroundBitmaps {
    private var loadedPath: String? = null
    private var loaded: Bitmap? = null

    /** The picture at [path], or null if it cannot be decoded (the colour is drawn instead). */
    @Synchronized
    fun get(path: String): Bitmap? {
        if (path != loadedPath) {
            loaded = BitmapFactory.decodeFile(path)
            loadedPath = path
        }
        return loaded
    }
}
