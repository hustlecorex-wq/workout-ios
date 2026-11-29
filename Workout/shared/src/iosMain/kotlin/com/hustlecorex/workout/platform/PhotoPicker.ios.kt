@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.hustlecorex.workout.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIGraphicsImageRenderer
import platform.UIKit.UIGraphicsImageRendererFormat
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.UIKit.UIViewController
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** The root view controller, set by MainViewController(), to present the picker from. */
internal var rootViewController: UIViewController? = null

private fun topViewController(): UIViewController? {
    var vc = rootViewController
    while (vc?.presentedViewController != null) vc = vc.presentedViewController
    return vc
}

/**
 * PHPickerViewController: the system photo picker, which needs no photo-library
 * permission (it runs out of process and hands back only what he picks). Android
 * used PickMultipleVisualMedia(5), the same idea.
 */
@Composable
actual fun rememberPhotoPicker(max: Int, onPicked: (List<ByteArray>) -> Unit): () -> Unit {
    val latest = rememberUpdatedState(onPicked)
    // The picker's delegate is weak: this remember is what keeps it alive.
    val delegate = remember { PickerDelegate { latest.value(it) } }
    return remember(max, delegate) {
        {
            val config = PHPickerConfiguration()
            config.selectionLimit = max.toLong()
            config.filter = PHPickerFilter.imagesFilter
            val picker = PHPickerViewController(configuration = config)
            picker.delegate = delegate
            topViewController()?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

private class PickerDelegate(
    private val onDone: (List<ByteArray>) -> Unit,
) : NSObject(), PHPickerViewControllerDelegateProtocol {

    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, completion = null)
        val results = didFinishPicking.filterIsInstance<PHPickerResult>()
        if (results.isEmpty()) return
        val out = arrayOfNulls<ByteArray>(results.size)
        var left = results.size
        results.forEachIndexed { i, result ->
            result.itemProvider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                val jpeg = data?.let { runCatching { shrinkToJpeg(it) }.getOrNull() }
                dispatch_async(dispatch_get_main_queue()) {
                    out[i] = jpeg
                    left -= 1
                    if (left == 0) onDone(out.filterNotNull())
                }
            }
        }
    }
}

/**
 * 1600 px on the long side, JPEG at 85 %, the numbers the Android upload used: a
 * raw iPhone photo is several MB, over the server's body limit once base64'd.
 * Drawing through UIGraphicsImageRenderer also applies the photo's orientation.
 */
private fun shrinkToJpeg(data: NSData): ByteArray? {
    val image = UIImage.imageWithData(data) ?: return null
    val (w, h) = image.size.useContents { width to height }
    if (w <= 0.0 || h <= 0.0) return null
    val k = minOf(1.0, 1600.0 / maxOf(w, h))
    val tw = kotlin.math.floor(w * k)
    val th = kotlin.math.floor(h * k)
    val format = UIGraphicsImageRendererFormat()
    format.scale = 1.0
    format.opaque = true
    val renderer = UIGraphicsImageRenderer(size = CGSizeMake(tw, th), format = format)
    val scaled = renderer.imageWithActions { _ -> image.drawInRect(CGRectMake(0.0, 0.0, tw, th)) }
    return UIImageJPEGRepresentation(scaled, 0.85)?.toByteArray()
}
