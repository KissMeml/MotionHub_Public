package com.haifeng.motionhub.scanner

import com.google.devtools.ksp.processing.CodeGenerator
import com.google.devtools.ksp.processing.Dependencies
import com.google.devtools.ksp.processing.KSPLogger
import com.google.devtools.ksp.processing.Resolver
import com.google.devtools.ksp.processing.SymbolProcessor
import com.google.devtools.ksp.processing.SymbolProcessorEnvironment
import com.google.devtools.ksp.processing.SymbolProcessorProvider
import com.google.devtools.ksp.symbol.ClassKind
import com.google.devtools.ksp.symbol.KSAnnotated
import com.google.devtools.ksp.symbol.KSClassDeclaration

private const val ANNOTATION = "com.haifeng.motionhub.core.hook.annotation.HookItem"
private const val API_ANNOTATION = "com.haifeng.motionhub.core.hook.annotation.API"
private const val GEN_PACKAGE = "com.haifeng.motionhub.core.hook.gen"
private const val GEN_CLASS = "HookItemEntryList"
private const val BASE_CLASS = "com.haifeng.motionhub.core.hook.base.BaseHookItem"

class HookItemProvider : SymbolProcessorProvider {
    override fun create(environment: SymbolProcessorEnvironment): SymbolProcessor =
        HookItemScanner(environment.codeGenerator, environment.logger)
}

/**
 * 扫描 @HookItem 和 @API 注解，生成 HookItemEntryList.getAllHookItems()。
 * @API 为强制开启的内部功能，不设置路径，只记录说明。
 * 类既可以是 class（反射无参构造）也可以是 object。
 */
class HookItemScanner(
    private val codeGenerator: CodeGenerator,
    private val logger: KSPLogger,
) : SymbolProcessor {
    private var generated = false

    override fun process(resolver: Resolver): List<KSAnnotated> {
        if (generated) return emptyList()
        val symbols = (resolver.getSymbolsWithAnnotation(ANNOTATION) + resolver.getSymbolsWithAnnotation(API_ANNOTATION))
            .filterIsInstance<KSClassDeclaration>()
            .distinctBy { it.qualifiedName?.asString() }
            .sortedBy { it.qualifiedName?.asString() }
            .toList()
        if (symbols.isEmpty()) return emptyList()

        val body = StringBuilder()
        for (symbol in symbols) {
            val name = symbol.qualifiedName!!.asString()
            val ann = symbol.annotations.first {
                it.annotationType.resolve().declaration.qualifiedName?.asString() in setOf(ANNOTATION, API_ANNOTATION)
            }
            val isApi = ann.annotationType.resolve().declaration.qualifiedName?.asString() == API_ANNOTATION
            val value = ann.arguments.firstOrNull { it.name?.asString() == "value" }?.value as? String ?: ""
            val instance = if (symbol.classKind == ClassKind.OBJECT) name else "$name()"
            val init = if (isApi) "initApi" else "initPath"
            val fixedKey = symbol.simpleName.asString()
            body.append("        list.add($instance.also { it.initKey(\"${fixedKey.escape()}\"); it.$init(\"${value.escape()}\") })\n")
        }
        symbols.groupBy { it.simpleName.asString() }.filter { it.value.size > 1 }.forEach { (n, list) ->
            logger.error("HookItemScanner: 功能类名重复 $n，固定配置名会冲突：${list.map { it.qualifiedName?.asString() }}")
        }

        val code = """
            |// 由 annotation-scanner 自动生成，请勿手动修改
            |package $GEN_PACKAGE
            |
            |object $GEN_CLASS {
            |    @JvmStatic
            |    fun getAllHookItems(): List<$BASE_CLASS> {
            |        val list = ArrayList<$BASE_CLASS>(${symbols.size})
            |$body        return list
            |    }
            |}
            |""".trimMargin()

        val deps = Dependencies(true, *symbols.mapNotNull { it.containingFile }.toTypedArray())
        codeGenerator.createNewFile(deps, GEN_PACKAGE, GEN_CLASS).use { it.write(code.toByteArray()) }
        logger.info("HookItemScanner: generated ${symbols.size} items")
        generated = true
        return emptyList()
    }

    private fun String.escape() = replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
}
