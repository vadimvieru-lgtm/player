package com.musicplayer.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Dă iconul aplicației ca "copertă" pentru notificare, lockscreen și controlul media. */
@OptIn(UnstableApi::class)
class IconBitmapLoader(private val ctx: Context) : BitmapLoader {
    private val icon: Bitmap by lazy {
        BitmapFactory.decodeResource(ctx.resources, R.drawable.ic_foreground)
    }

    override fun supportsMimeType(mimeType: String): Boolean = true

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        Futures.immediateFuture(BitmapFactory.decodeByteArray(data, 0, data.size) ?: icon)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = Futures.immediateFuture(icon)
}
