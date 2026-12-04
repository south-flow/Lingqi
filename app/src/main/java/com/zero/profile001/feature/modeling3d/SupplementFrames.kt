package com.zero.profile001.feature.modeling3d

// Keep the original target-defining first frame and distributed old viewpoints,
// leaving 120 of the 180 capture slots available for the new pass.
internal fun retainFramesForSupplement(frames: List<String>): List<String> {
    if (frames.size <= 60) return frames.toList()
    return List(60) { index -> frames[index * (frames.size - 1) / 59] }
}
