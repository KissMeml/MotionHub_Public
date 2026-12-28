package androidx.graphics.path

import android.graphics.PointF

/**
 * 纯 Java/Kotlin 实现的 androidx.graphics.path.PathSegment 替代类。
 *
 * 原版 graphics-path 在 Dalvik 上会在静态初始化时 System.loadLibrary("androidx.graphics.path")，
 * 本模块作为 Xposed 模块注入快手进程时原生库不在宿主搜索路径中，会直接闪退，因此提供该轻量实现。
 */
class PathSegment(
    val type: Type,
    val points: Array<PointF>,
    val weight: Float,
) {
    enum class Type {
        Move,
        Line,
        Quadratic,
        Conic,
        Cubic,
        Close,
        Done,
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is PathSegment) return false
        return type == other.type && weight == other.weight && points.contentEquals(other.points)
    }

    override fun hashCode(): Int {
        var result = type.hashCode()
        result = 31 * result + points.contentHashCode()
        result = 31 * result + weight.hashCode()
        return result
    }

    override fun toString(): String = "PathSegment(type=$type, weight=$weight)"
}
