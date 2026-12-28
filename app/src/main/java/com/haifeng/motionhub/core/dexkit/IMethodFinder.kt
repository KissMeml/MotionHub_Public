package com.haifeng.motionhub.core.dexkit

/**
 * 实现该接口的功能需要用 DexKit 查找混淆后的类和方法。
 */
interface IMethodFinder {
    fun startFind(finder: MethodFinder)

    fun getMethod(finder: MethodFinder) = startFind(finder)
}
