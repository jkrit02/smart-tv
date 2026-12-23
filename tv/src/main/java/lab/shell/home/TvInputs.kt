package lab.shell.home

import android.content.Context
import android.media.tv.TvInputManager
import lab.shell.document.TvInputId

/**
 * The TV's Inputs a device can be plugged into. Tuners aren't among them, as they open as channels, and nor is a device
 * that HDMI tells of (it comes and goes with the device being on): its HDMI port is.
 */
fun tvInputs(context: Context): List<TvInput> {
    val manager = context.getSystemService(TvInputManager::class.java) ?: return emptyList()
    return manager.tvInputList
        .filter { it.isPassthroughInput && it.parentId == null && !it.isHidden(context) }
        .map { TvInput(TvInputId(it.id), (it.loadCustomLabel(context) ?: it.loadLabel(context) ?: it.id).toString()) }
        .sortedBy { it.label }
}
