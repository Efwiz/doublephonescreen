package com.efwiz.doublephonescreen.input

data class CursorRoute(
    val remote: Boolean,
    val x: Float,
    val y: Float,
    val normalizedX: Float,
    val normalizedY: Float
)

class VirtualCursorManager {
    private var x = 0f
    private var y = 0f
    private var initialized = false

    fun initialize(screenX: Float, screenY: Float, serverHalfOffset: Int, screenWidth: Int, halfHeight: Int) {
        x = screenX.coerceIn(0f, screenWidth.toFloat())
        y = (screenY + serverHalfOffset).coerceIn(0f, halfHeight * 2f)
        initialized = true
    }

    fun moveRelative(
        deltaX: Float,
        deltaY: Float,
        screenWidth: Int,
        halfHeight: Int,
        clientOnTop: Boolean,
        serverHalfOffset: Int
    ): CursorRoute {
        if (!initialized) {
            initialize(
                screenWidth / 2f,
                halfHeight / 2f,
                serverHalfOffset,
                screenWidth,
                halfHeight
            )
        }
        x = (x + deltaX).coerceIn(0f, screenWidth.toFloat())
        y = (y + deltaY).coerceIn(0f, halfHeight * 2f)
        return route(screenWidth, halfHeight, clientOnTop, serverHalfOffset)
    }

    fun route(
        screenWidth: Int,
        halfHeight: Int,
        clientOnTop: Boolean,
        serverHalfOffset: Int
    ): CursorRoute {
        val remote = if (clientOnTop) y < halfHeight else y >= halfHeight
        val remoteOffset = if (clientOnTop) 0 else halfHeight
        val routedY = if (remote) y - remoteOffset else y - serverHalfOffset
        return CursorRoute(
            remote = remote,
            x = x,
            y = routedY,
            normalizedX = (x / screenWidth.coerceAtLeast(1)).coerceIn(0f, 1f),
            normalizedY = (routedY / halfHeight.coerceAtLeast(1)).coerceIn(0f, 1f)
        )
    }

    fun isInitialized(): Boolean = initialized
}
