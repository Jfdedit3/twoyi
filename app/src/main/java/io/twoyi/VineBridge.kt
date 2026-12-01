/* SPDX-License-Identifier: GPL-3.0-only */
package io.twoyi
import android.view.Surface
import com.hexadecinull.vineos.`native`.VineRuntime
object VineBridge {
    @JvmStatic fun open(path:String):Long = if(VineRuntime.isLoaded) VineRuntime.openDisplay(path) else 0
    @JvmStatic fun rate(h:Long,fps:Int)=VineRuntime.setDisplayFrameRate(h,fps)
    @JvmStatic fun attach(h:Long,s:Surface)=VineRuntime.attachSurface(h,s)
    @JvmStatic fun start(h:Long)=VineRuntime.startRendering(h)
    @JvmStatic fun detach(h:Long)=VineRuntime.detachSurface(h)
    @JvmStatic fun stop(h:Long)=VineRuntime.stopRendering(h)
    @JvmStatic fun info(h:Long):LongArray=VineRuntime.displayInfo(h)
    @JvmStatic fun close(h:Long)=VineRuntime.closeDisplay(h)
}
