package com.efwiz.doublephonescreen.network

internal object FrameProtocol {
    const val PORT = 8888
    const val TYPE_FRAME = 1
    const val TYPE_CURSOR = 2
    const val TYPE_TOUCH = 3
    const val TYPE_KEY = 4
    const val TYPE_POINTER = 5
    const val MAX_FRAME_BYTES = 8 * 1024 * 1024
}
