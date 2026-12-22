package dev.frost819.newbv.app.util

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import dev.frost819.newbv.core.log.Loggers

/**
 * 让 Compose 忽略「不读屏」的辅助功能服务。
 *
 * Compose 只要发现系统里开着任何辅助功能服务，就会在每次界面变化时重新计算整棵语义树并发送
 * 辅助功能事件（AndroidComposeViewAccessibilityDelegateCompat）。在电视上这占了主线程约三成时间，
 * 焦点动画因此掉帧。但有些服务只是用辅助功能接口拦截按键，例如 Glass Pro Launcher 用它接管主页键，
 * 它们根本不读界面内容。
 *
 * 这里在**所有**已开启的服务都在 [KEY_ONLY_SERVICES] 里时，把 Compose 看到的服务列表清空，
 * 让它跳过这部分工作。只要有其他服务（如 VoiceView、TalkBack）开着，就什么都不做；
 * 之后系统辅助功能状态变化时，Compose 自己的监听会先恢复真实列表，我们再按同样规则重新判断，
 * 所以读屏用户不会受影响。
 *
 * 通过反射修改 Compose 内部字段，字段名在 proguard-rules.pro 中保留；
 * Compose 升级后若字段不存在，只会记录日志并保持默认行为。
 */
object ComposeA11yGate {
    private val logger = Loggers.get("ComposeA11yGate")

    /** 只用辅助功能接口处理按键、不需要读取 Compose 界面的服务。 */
    private val KEY_ONLY_SERVICES = setOf("com.glassprolauncher")

    /**
     * 在 [root] 下找到 Compose 宿主视图并应用规则，同时监听系统辅助功能状态变化。
     * 须在内容已附加到窗口后调用（例如 decorView.post 中）。
     */
    fun install(root: View) {
        val manager = root.context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager ?: return
        val reapply = { apply(root, manager) }
        val a11yListener = AccessibilityManager.AccessibilityStateChangeListener { root.post(reapply) }
        val touchListener = AccessibilityManager.TouchExplorationStateChangeListener { root.post(reapply) }
        manager.addAccessibilityStateChangeListener(a11yListener)
        manager.addTouchExplorationStateChangeListener(touchListener)
        root.addOnAttachStateChangeListener(
            object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {}

                override fun onViewDetachedFromWindow(v: View) {
                    manager.removeAccessibilityStateChangeListener(a11yListener)
                    manager.removeTouchExplorationStateChangeListener(touchListener)
                    v.removeOnAttachStateChangeListener(this)
                }
            },
        )
        reapply()
    }

    private fun apply(
        root: View,
        manager: AccessibilityManager,
    ) {
        val services = manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
        if (services.isEmpty()) return
        val keyOnly =
            services.all { info ->
                info.resolveInfo?.serviceInfo?.packageName in KEY_ONLY_SERVICES
            }
        if (!keyOnly || manager.isTouchExplorationEnabled) return
        forEachComposeDelegate(root) { delegate ->
            runCatching {
                val field = delegate.javaClass.getDeclaredField("enabledServices")
                field.isAccessible = true
                field.set(delegate, emptyList<AccessibilityServiceInfo>())
            }.onFailure { logger.warn(it) { "无法关闭 Compose 辅助功能处理" } }
        }
        logger.info { "只有按键类辅助功能服务，已跳过 Compose 语义处理" }
    }

    private fun forEachComposeDelegate(
        view: View,
        action: (Any) -> Unit,
    ) {
        val delegate =
            runCatching {
                view.javaClass.getDeclaredField("composeAccessibilityDelegate").run {
                    isAccessible = true
                    get(view)
                }
            }.getOrNull()
        if (delegate != null) action(delegate)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) forEachComposeDelegate(view.getChildAt(i), action)
        }
    }
}
