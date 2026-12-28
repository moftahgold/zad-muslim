package com.zadalmuslim.app.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser

/** Shapes of the design, in its own units (the screen is 390 wide). */
object Art {
    const val GIRIH_WIDTH = 80.44f
    const val GIRIH_HEIGHT = 139.33f

    /** One tile of the pattern of twelve pointed stars. */
    val girih: Path by lazy { path(GIRIH) }
    val farHill: Path by lazy { path("M0 304c36-20 72-26 112-12s66 10 104-10 112-26 174 4v140H0z") }
    val nearHill: Path by lazy { path("M0 338c52-22 96-20 150-8s96 0 140-14 74-8 100 2v110H0z") }
    val mosque: Path by lazy { path(MOSQUE) }
    val lights: Path by lazy { path(LIGHTS) }
    val crescent: Path by lazy { path("M6 -31a31 31 0 1 0 25 38a25 25 0 1 1 -25 -38z") }

    /** The pointed arch that frames the picture on several screens. */
    fun arch(left: Float, top: Float, width: Float, height: Float, inset: Float = 0f): Path {
        val m = left + width / 2
        val right = left + width - inset
        val l = left + inset
        val y = { part: Float -> top + height * part + inset * (1 - part * 1.6f).coerceAtLeast(0f) }
        return Path().apply {
            moveTo(l, top + height)
            lineTo(l, top + height * 0.6f)
            quadraticTo(l, top + height * 0.44f, l + width * 0.1f, top + height * 0.43f)
            quadraticTo(l + width * 0.13f, y(0.26f), left + width * 0.3f, y(0.2f))
            quadraticTo(left + width * 0.43f, y(0.14f), m, y(0f))
            quadraticTo(left + width * 0.57f, y(0.14f), left + width * 0.7f, y(0.2f))
            quadraticTo(right - width * 0.13f, y(0.26f), right - width * 0.1f, top + height * 0.43f)
            quadraticTo(right, top + height * 0.44f, right, top + height * 0.6f)
            lineTo(right, top + height)
        }
    }

    fun path(data: String): Path = PathParser().parsePathString(data).toPath()

    /** Where the sun or moon stands behind the mosque at each of the six times. */
    val sky = listOf(
        Offset(75f, 318f), Offset(80f, 268f), Offset(112f, 150f), Offset(94f, 205f), Offset(82f, 290f), Offset(112f, 164f),
    )

    /** How brightly the windows of the mosque are lit at each of the six times. */
    val windowLight = listOf(0.8f, 0f, 0f, 0f, 0.9f, 0.95f)

    private const val GIRIH =
        "M3.0 72.6L0.0 78.2L-3.0 72.6L-8.5 69.7L-3.0 66.7L-0.0 61.2L3.0 66.7L8.5 69.7ZM43.2 142.3L40.2 147.8L37.3 142.3L3" +
        "1.7 139.3L37.3 136.4L40.2 130.8L43.2 136.4L48.7 139.3ZM43.2 3.0L40.2 8.5L37.3 3.0L31.7 0.0L37.3 -3.0L40.2 -8.5L4" +
        "3.2 -3.0L48.7 -0.0ZM19.0 38.9L12.8 39.1L16.1 33.8L15.9 27.5L21.2 30.8L27.5 30.6L24.1 35.9L24.4 42.2ZM83.4 72.6L8" +
        "0.4 78.2L77.5 72.6L71.9 69.7L77.5 66.7L80.4 61.2L83.4 66.7L88.9 69.7ZM59.3 108.5L53.0 108.8L56.3 103.4L56.1 97.1" +
        "L61.4 100.5L67.7 100.3L64.4 105.6L64.6 111.9ZM16.1 105.6L12.8 100.3L19.0 100.5L24.4 97.1L24.1 103.4L27.5 108.8L2" +
        "1.2 108.5L15.9 111.9ZM56.3 35.9L53.0 30.6L59.3 30.8L64.6 27.5L64.4 33.8L67.7 39.1L61.4 38.9L56.1 42.2ZM8.2 92.9L" +
        "12.8 100.3L4.1 99.9L0.0 107.6L-4.1 99.9L-12.8 100.3L-8.2 92.9L-12.8 85.5L-4.1 85.8L-0.0 78.2L4.1 85.8L12.7 85.5Z" +
        "M8.2 46.4L12.8 53.8L4.1 53.5L0.0 61.2L-4.1 53.5L-12.8 53.8L-8.2 46.4L-12.8 39.1L-4.1 39.4L-0.0 31.7L4.1 39.4L12." +
        "7 39.1ZM48.4 116.1L53.0 123.5L44.3 123.2L40.2 130.8L36.1 123.2L27.5 123.5L32.1 116.1L27.5 108.8L36.1 109.1L40.2 " +
        "101.4L44.3 109.1L53.0 108.8ZM48.4 23.2L53.0 30.6L44.3 30.3L40.2 37.9L36.1 30.3L27.5 30.6L32.1 23.2L27.5 15.9L36." +
        "1 16.2L40.2 8.5L44.3 16.2L53.0 15.9ZM88.6 92.9L93.2 100.3L84.5 99.9L80.4 107.6L76.4 99.9L67.7 100.3L72.3 92.9L67" +
        ".7 85.5L76.4 85.8L80.4 78.2L84.5 85.8L93.2 85.5ZM88.6 46.4L93.2 53.8L84.5 53.5L80.4 61.2L76.4 53.5L67.7 53.8L72." +
        "3 46.4L67.7 39.1L76.4 39.4L80.4 31.7L84.5 39.4L93.2 39.1ZM21.1 145.0L27.5 155.2L15.4 154.8L15.9 166.8L5.7 160.4L" +
        "0.0 171.1L-5.7 160.4L-15.9 166.8L-15.4 154.8L-27.5 155.2L-21.1 145.0L-31.7 139.3L-21.1 133.7L-27.5 123.5L-15.4 1" +
        "23.9L-15.9 111.9L-5.7 118.2L-0.0 107.6L5.7 118.2L15.9 111.9L15.4 123.9L27.5 123.5L21.1 133.7L31.7 139.3ZM21.1 5." +
        "7L27.5 15.9L15.4 15.4L15.9 27.5L5.7 21.1L0.0 31.7L-5.7 21.1L-15.9 27.5L-15.4 15.4L-27.5 15.9L-21.1 5.7L-31.7 0.0" +
        "L-21.1 -5.7L-27.5 -15.9L-15.4 -15.4L-15.9 -27.5L-5.7 -21.1L-0.0 -31.7L5.7 -21.1L15.9 -27.5L15.4 -15.4L27.5 -15.9" +
        "L21.1 -5.7L31.7 -0.0ZM61.3 75.3L67.7 85.5L55.7 85.1L56.1 97.1L45.9 90.8L40.2 101.4L34.6 90.8L24.4 97.1L24.8 85.1" +
        "L12.7 85.5L19.1 75.3L8.5 69.7L19.1 64.0L12.7 53.8L24.8 54.2L24.4 42.2L34.6 48.6L40.2 37.9L45.9 48.6L56.1 42.2L55" +
        ".7 54.2L67.7 53.8L61.3 64.0L71.9 69.7ZM101.5 145.0L107.9 155.2L95.9 154.8L96.3 166.8L86.1 160.4L80.4 171.1L74.8 " +
        "160.4L64.6 166.8L65.0 154.8L53.0 155.2L59.4 145.0L48.7 139.3L59.4 133.7L53.0 123.5L65.0 123.9L64.6 111.9L74.8 11" +
        "8.2L80.4 107.6L86.1 118.2L96.3 111.9L95.9 123.9L107.9 123.5L101.5 133.7L112.2 139.3ZM101.5 5.7L107.9 15.9L95.9 1" +
        "5.4L96.3 27.5L86.1 21.1L80.4 31.7L74.8 21.1L64.6 27.5L65.0 15.4L53.0 15.9L59.4 5.7L48.7 0.0L59.4 -5.7L53.0 -15.9" +
        "L65.0 -15.4L64.6 -27.5L74.8 -21.1L80.4 -31.7L86.1 -21.1L96.3 -27.5L95.9 -15.4L107.9 -15.9L101.5 -5.7L112.2 -0.0Z"

    private const val MOSQUE =
        "M46 380V338h144V380zM47 338v-4q2.5 -3 5 0v4zM55 338v-4q2.5 -3 5 0v4zM63 338v-4q2.5 -3 5 0v4zM71 338v-4q2.5 -3 5 " +
        "0v4zM79 338v-4q2.5 -3 5 0v4zM87 338v-4q2.5 -3 5 0v4zM95 338v-4q2.5 -3 5 0v4zM103 338v-4q2.5 -3 5 0v4zM111 338v-4" +
        "q2.5 -3 5 0v4zM119 338v-4q2.5 -3 5 0v4zM127 338v-4q2.5 -3 5 0v4zM135 338v-4q2.5 -3 5 0v4zM143 338v-4q2.5 -3 5 0v" +
        "4zM151 338v-4q2.5 -3 5 0v4zM159 338v-4q2.5 -3 5 0v4zM167 338v-4q2.5 -3 5 0v4zM175 338v-4q2.5 -3 5 0v4zM183 338v-" +
        "4q2.5 -3 5 0v4zM88 336v-15h60v15zM87 322c-5.0 -23.5 10.5 -37.0 22.9 -47.0q6.2 -4.5 8.1 -9.0q1.9 4.5 8.1 9.0c12.4" +
        " 10.1 27.9 23.5 22.9 47.0zM117.4 268v-11h1.2v11zM119.2 248.5a4 4 0 1 0 2.8 5.0a3.2 3.2 0 1 1 -2.8 -5.0zM52 335c-" +
        "1.9 -8.8 4.1 -13.9 8.9 -17.6q2.4 -1.7 3.1 -3.4q0.7 1.7 3.1 3.4c4.8 3.8 10.8 8.8 8.9 17.6zM160 335c-1.9 -8.8 4.1 " +
        "-13.9 8.9 -17.6q2.4 -1.7 3.1 -3.4q0.7 1.7 3.1 3.4c4.8 3.8 10.8 8.8 8.9 17.6zM25.0 380L26.0 316.1h8.0L35.0 380zM2" +
        "6.6 316.1V280.6h6.7V316.1zM22.4 312.1h15.2v2.2l-3.4 4h-8.4l-3.4 -4zM23.6 276.6h12.8v2.2l-2.9 4h-7.0l-2.9 -4zM27." +
        "6 277.6V253.0h4.8V277.6zM26.3 254.0q2.4 -5 3.7 -16q1.3 11 3.7 16zM29.5 240v-9h1v9zM201.0 380L202.0 316.1h8.0L211" +
        ".0 380zM202.6 316.1V280.6h6.7V316.1zM198.4 312.1h15.2v2.2l-3.4 4h-8.4l-3.4 -4zM199.6 276.6h12.8v2.2l-2.9 4h-7.0l" +
        "-2.9 -4zM203.6 277.6V253.0h4.8V277.6zM202.3 254.0q2.4 -5 3.7 -16q1.3 11 3.7 16zM205.5 240v-9h1v9z"

    private const val LIGHTS =
        "M55.5 374v-18.6q0 -3.8 4.5 -5.4q4.5 1.6 4.5 5.4v18.6zM73.5 374v-18.6q0 -3.8 4.5 -5.4q4.5 1.6 4.5 5.4v18.6zM153.5" +
        " 374v-18.6q0 -3.8 4.5 -5.4q4.5 1.6 4.5 5.4v18.6zM171.5 374v-18.6q0 -3.8 4.5 -5.4q4.5 1.6 4.5 5.4v18.6zM108.0 380" +
        "v-24.0q0 -8.4 10.0 -12.0q10.0 3.6 10.0 12.0v24.0zM95.5 333v-6.0q0 -2.1 2.5 -3.0q2.5 0.9 2.5 3.0v6.0zM105.5 333v-" +
        "6.0q0 -2.1 2.5 -3.0q2.5 0.9 2.5 3.0v6.0zM115.5 333v-6.0q0 -2.1 2.5 -3.0q2.5 0.9 2.5 3.0v6.0zM125.5 333v-6.0q0 -2" +
        ".1 2.5 -3.0q2.5 0.9 2.5 3.0v6.0zM135.5 333v-6.0q0 -2.1 2.5 -3.0q2.5 0.9 2.5 3.0v6.0z"
}
