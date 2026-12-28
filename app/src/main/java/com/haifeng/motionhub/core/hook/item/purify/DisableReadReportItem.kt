package com.haifeng.motionhub.core.hook.item.purify

import com.haifeng.motionhub.core.HookEnv
import com.haifeng.motionhub.core.hook.annotation.HookItem
import com.haifeng.motionhub.core.hook.base.BaseSwitchFunctionHookItem
import com.haifeng.motionhub.core.hook.hookBefore
import com.haifeng.motionhub.core.log.MotionLog
import com.haifeng.motionhub.core.util.HostVersion
import com.haifeng.motionhub.core.util.findMethodOrNull
import com.haifeng.motionhub.core.util.toHostClassOrNull
import java.util.concurrent.atomic.AtomicBoolean

/** 辅助功能/聊天/禁用已读上报：私聊好友发送的消息不上报已读回执。 */
@HookItem("辅助功能/聊天/禁用已读上报")
class DisableReadReportItem : BaseSwitchFunctionHookItem() {
    override fun isEnabledByDefault(): Boolean = true

    override var isEnabled: Boolean
        get() = super.isEnabled
        set(value) {
            super.isEnabled = value
            ReadReportDisabler.featureActive = value
        }

    override fun loadHook(classLoader: ClassLoader) {
        if (!HostVersion.isSupported()) return
        ReadReportDisabler.featureActive = isEnabled
        ReadReportDisabler.install()
    }
}

/**
 * 禁用私聊已读上报：
 * 拦截快手 KMP IM SDK 的 Message.Read / Message.ReadAll Klink 请求，
 * 阅读私聊好友消息时只在本地标记已读，不向服务器上报已读回执。
 */
object ReadReportDisabler {
    private const val MANAGER_CLASS =
        "com.kwai.kmp.imsdk.internal.logic.conversation.IMConversationManager"

    @Volatile
    var featureActive: Boolean = true

    private var installed = false
    private val loggedSingleRead = AtomicBoolean(false)
    private val loggedReadAll = AtomicBoolean(false)

    private val unitValue: Any? by lazy {
        runCatching {
            Class.forName("xkn.s1", false, HookEnv.hostClassLoader)
                .getDeclaredField("a").apply { isAccessible = true }.get(null)
        }.getOrNull() ?: Unit
    }

    fun install() {
        if (installed) return
        installed = true
        val managerClass = MANAGER_CLASS.toHostClassOrNull()
        if (managerClass == null) {
            HookEnv.log("ReadReportDisabler: $MANAGER_CLASS not found")
            return
        }

        // sendConversationReadRequest(tjb.a chatTarget, long readSeq, Continuation): 发送 Message.Read
        val sendRead = managerClass.findMethodOrNull {
            it.declaringClass == managerClass && it.name == "z0" && it.parameterCount == 3 &&
                it.parameterTypes[0].name == "tjb.a" &&
                it.parameterTypes[1] == Long::class.javaPrimitiveType
        }
        if (sendRead != null) {
            sendRead.hookBefore { param ->
                if (!featureActive) return@hookBefore
                val target = param.args.getOrNull(0) ?: return@hookBefore
                val typeObj = runCatching {
                    target.javaClass.methods.firstOrNull { it.name == "c" && it.parameterCount == 0 }
                        ?.invoke(target)
                }.getOrNull()
                val typeName = typeObj?.toString()
                val typeValue = runCatching {
                    typeObj?.javaClass?.methods?.firstOrNull { it.name == "getValue" && it.parameterCount == 0 }
                        ?.invoke(typeObj) as? Int
                }.getOrNull()
                val isSingle = typeName == "SINGLE" || typeValue == 0
                if (isSingle) {
                    val targetId = runCatching {
                        target.javaClass.methods.firstOrNull { it.name == "b" && it.parameterCount == 0 }
                            ?.invoke(target)?.toString()
                    }.getOrNull()
                    if (loggedSingleRead.compareAndSet(false, true)) {
                        MotionLog.i("read report: suppressing private Message.Read (first target=$targetId)")
                    } else {
                        MotionLog.verbose("read report: suppress Message.Read target=$targetId seq=${param.args.getOrNull(1)}")
                    }
                    param.result = unitValue
                }
            }
            HookEnv.log("ReadReportDisabler: Message.Read hook installed")
        } else {
            HookEnv.log("ReadReportDisabler: sendConversationReadRequest(z0) not found")
        }

        // sendMessageReadAllRequest(int, Continuation): 发送 Message.ReadAll（全部已读也会上报私聊已读）
        val sendReadAll = managerClass.findMethodOrNull {
            it.declaringClass == managerClass && it.name == "A0" && it.parameterCount == 2 &&
                it.parameterTypes[0] == Int::class.javaPrimitiveType &&
                it.parameterTypes[1].name == "hln.a"
        }
        if (sendReadAll != null) {
            sendReadAll.hookBefore { param ->
                if (!featureActive) return@hookBefore
                if (loggedReadAll.compareAndSet(false, true)) {
                    MotionLog.i("read report: suppressing Message.ReadAll")
                }
                param.result = unitValue
            }
            HookEnv.log("ReadReportDisabler: Message.ReadAll hook installed")
        } else {
            HookEnv.log("ReadReportDisabler: sendMessageReadAllRequest(A0) not found")
        }
    }
}
