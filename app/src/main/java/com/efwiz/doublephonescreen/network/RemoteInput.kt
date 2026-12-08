package com.efwiz.doublephonescreen.network

sealed class RemoteInput {
    data class Touch(
        val action: Int,
        val x: Float,
        val y: Float,
        val metaState: Int = 0
    ) : RemoteInput()

    data class Pointer(
        val action: Int,
        val x: Float,
        val y: Float,
        val buttonState: Int = 0,
        val metaState: Int = 0,
        val actionButton: Int = 0,
        val horizontalScroll: Float = 0f,
        val verticalScroll: Float = 0f
    ) : RemoteInput()

    data class Key(
        val keyCode: Int,
        val action: Int,
        val metaState: Int = 0,
        val repeatCount: Int = 0
    ) : RemoteInput()
}
