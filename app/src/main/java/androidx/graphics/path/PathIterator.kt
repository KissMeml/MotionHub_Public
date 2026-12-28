package androidx.graphics.path

import android.graphics.Path
import android.graphics.PointF
import kotlin.math.abs

/**
 * 纯 Java/Kotlin 实现的 androidx.graphics.path.PathIterator 替代类。
 *
 * 使用 Android 平台自带的 [Path.approximate] 将路径离散为折线段（Move/Line/Close），
 * 避免原版 graphics-path 依赖 libandroidx.graphics.path.so 在 Xposed 宿主进程中加载失败导致闪退。
 * Compose 的 AndroidPathIterator 只依赖该类的公开接口。
 */
class PathIterator(
    val path: Path,
    val conicEvaluation: ConicEvaluation = ConicEvaluation.AsQuadratics,
    val tolerance: Float = 0.25f,
) : Iterator<PathSegment> {

    enum class ConicEvaluation {
        AsConic,
        AsQuadratics,
    }

    private class Segment(
        val type: PathSegment.Type,
        val values: FloatArray,
        val weight: Float = 0f,
    )

    private val segments: List<Segment> = buildSegments(path, tolerance)
    private var index = 0

    fun calculateSize(forcedClosed: Boolean = false): Int = segments.size

    override fun hasNext(): Boolean = index < segments.size

    fun peek(): PathSegment.Type = segments.getOrNull(index)?.type ?: PathSegment.Type.Done

    fun next(points: FloatArray, offset: Int = 0): PathSegment.Type {
        val segment = segments.getOrNull(index) ?: return PathSegment.Type.Done
        index++
        when (segment.type) {
            PathSegment.Type.Move -> {
                points[offset] = segment.values[0]
                points[offset + 1] = segment.values[1]
            }
            PathSegment.Type.Line -> {
                points[offset] = segment.values[0]
                points[offset + 1] = segment.values[1]
                points[offset + 2] = segment.values[2]
                points[offset + 3] = segment.values[3]
            }
            else -> Unit
        }
        return segment.type
    }

    fun next(points: FloatArray): PathSegment.Type = next(points, 0)

    override fun next(): PathSegment {
        val segment = segments.getOrNull(index) ?: return PathSegment(PathSegment.Type.Done, emptyArray(), 0f)
        index++
        val points: Array<PointF> = when (segment.type) {
            PathSegment.Type.Move, PathSegment.Type.Line,
            PathSegment.Type.Quadratic, PathSegment.Type.Conic,
            PathSegment.Type.Cubic -> Array(segment.values.size / 2) { i ->
                PointF(segment.values[i * 2], segment.values[i * 2 + 1])
            }
            else -> emptyArray()
        }
        return PathSegment(segment.type, points, segment.weight)
    }

    @Suppress("unused")
    fun remove() {
        throw UnsupportedOperationException("Operation is not supported for read-only collection")
    }

    private companion object {
        private const val ClosedEpsilon = 0.01f

        fun buildSegments(path: Path, tolerance: Float): List<Segment> {
            val error = tolerance.takeIf { it.isFinite() && it > 0f }?.coerceIn(0.05f, 2f) ?: 0.25f
            val approx = try {
                path.approximate(error)
            } catch (_: Throwable) {
                return emptyList()
            }
            if (approx.size < 3) return emptyList()
            val result = ArrayList<Segment>()
            val contour = ArrayList<Pair<Float, Float>>()

            fun flushContour() {
                if (contour.isEmpty()) return
                val first = contour.first()
                val last = contour.last()
                val closed = contour.size > 1 &&
                    abs(last.first - first.first) <= ClosedEpsilon &&
                    abs(last.second - first.second) <= ClosedEpsilon
                result += Segment(PathSegment.Type.Move, floatArrayOf(first.first, first.second))
                var prev = first
                val end = if (closed) contour.size - 1 else contour.size
                for (i in 1 until end) {
                    val point = contour[i]
                    if (point.first == prev.first && point.second == prev.second) continue
                    result += Segment(
                        PathSegment.Type.Line,
                        floatArrayOf(prev.first, prev.second, point.first, point.second),
                    )
                    prev = point
                }
                if (closed) {
                    result += Segment(PathSegment.Type.Close, FloatArray(0))
                }
                contour.clear()
            }

            var started = false
            var prevFraction = 0f
            var i = 0
            while (i + 2 < approx.size) {
                val fraction = approx[i]
                val x = approx[i + 1]
                val y = approx[i + 2]
                i += 3
                if (!fraction.isFinite() || !x.isFinite() || !y.isFinite()) continue
                val last = contour.lastOrNull()
                val newContour = !started ||
                    fraction < prevFraction - 1e-6f ||
                    (abs(fraction - prevFraction) <= 1e-6f && last != null &&
                        (abs(x - last.first) > 0.01f || abs(y - last.second) > 0.01f))
                if (newContour) {
                    if (started) flushContour()
                    started = true
                }
                contour += x to y
                prevFraction = fraction
            }
            flushContour()
            return result
        }
    }
}
