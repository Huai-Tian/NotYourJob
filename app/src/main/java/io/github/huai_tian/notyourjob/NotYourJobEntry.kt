package io.github.huai_tian.notyourjob

import android.annotation.TargetApi
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import io.github.libxposed.api.XposedInterface.HookBuilder
import io.github.libxposed.api.XposedInterface.Hooker
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import java.lang.reflect.Executable
import java.lang.reflect.Method
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "NotYourJob"

// 公开 API 位布局, SDK 27-34: SYSTEM_FIXED 0x10 | POLICY_FIXED 0x04
private const val API_FIXED_MASK = 0x14

// Kotlin 权限子系统内部位布局, SDK 35+: POLICY_FIXED 1 shl 7 | SYSTEM_FIXED 1 shl 8
private const val KOTLIN_FIXED_MASK = 0x180

// SDK 27: 权限逻辑全部在 PMS 内部, 调用状态类读方法的七处
private val PMS_27_CALLERS = listOf(
    "grantRequestedRuntimePermissionsForUser",
    "isPermissionRevokedByPolicy",
    "grantRuntimePermission",
    "revokeRuntimePermission",
    "getPermissionFlags",
    "shouldShowRequestPermissionRationale",
    "resetUserChangesToRuntimePermissionsAndFlagsLPw",
)

// 开机默认授权与恢复判定, SDK 27-29 为进程内直调链, 有内联风险
private val DPGP_CALLERS = listOf("grantRuntimePermissions", "revokeRuntimePermissions")

// SDK 28-34: PermissionManagerService 及 Impl 内消费 FIXED 语义的调用方,
// 名字取各版本并集, 找不到的自动跳过
private val PERM_28_34_CALLERS = listOf(
    "getPermissionFlags",
    "getPermissionFlagsInternal",
    "grantRuntimePermission",
    "grantRuntimePermissionInternal",
    "revokeRuntimePermission",
    "revokeRuntimePermissionInternal",
    "grantRequestedRuntimePermissions",
    "grantRequestedRuntimePermissionsForUser",
    "grantRequestedRuntimePermissionsInternal",
    "restorePermissionState",
    "inheritPermissionStateToNewImplicitPermissionLocked",
    "setWhitelistedRestrictedPermissionsForUser",
    "setWhitelistedRestrictedPermissionsForUsers",
    "setAllowlistedRestrictedPermissionsInternal",
    "shouldShowRequestPermissionRationale",
    "isPermissionRevokedByPolicy",
    "revokeRuntimePermissionsIfPermissionDefinitionChangedInternal",
    "resetRuntimePermissionsInternal",
)

// SDK 35+: Kotlin PermissionService 内消费 FIXED 语义的方法,
// isSinglePermissionGranted 为热路径且只读授予位, 有意豁免
private val KOTLIN_SERVICE_CALLERS = listOf(
    "setRuntimePermissionGranted",
    "getPermissionFlags",
    "getAllPermissionStates",
    "isPermissionRevokedByPolicy",
    "shouldShowRequestPermissionRationale",
    "updatePermissionFlags",
    "getPermissionRequestState",
)

// SDK 35+: 策略层直调读取的方法
private val KOTLIN_POLICY_CALLERS = listOf(
    "updatePermissionExemptFlags",
    "resetRuntimePermissions",
    "evaluatePermissionState",
    "inheritImplicitPermissionStates",
)

class NotYourJobEntry : XposedModule() {
    private var systemClassLoader: ClassLoader? = null
    private val hookedIds = mutableSetOf<String>()
    private var deoptimizedCount = 0

    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        val classLoader = param.classLoader
        systemClassLoader = classLoader
        applySystemServer(classLoader)
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    override fun onPackageLoaded(param: PackageLoadedParam) {
        if (param.packageName == "com.oplus.notificationmanager" && param.isFirstPackage) {
            applyNotificationCenterUnlock(param.defaultClassLoader)
        }
    }

    // ColorOS 16: 通知中心在本地资源里维护品牌锁定名单(一加/OPPO/realme 各一份),
    // 命中且当前开启的包, 其"允许通知"开关被 UI 层禁用, 与系统权限状态无关。
    // 令名单查询返回空表, 三个消费方(详情页/列表项/控制器)一并无锁,
    // 服务端 canModifyNotificationPermission 检查由 system_server 侧剥位放行。
    private fun applyNotificationCenterUnlock(classLoader: ClassLoader) {
        try {
            val backend = findClassOrNull(classLoader, "com.oplus.notificationmanager.NotificationBackend")
            if (backend == null) {
                log(Log.WARN, TAG, "notification center backend not found, local lock untouched")
                return
            }
            val firstHit = AtomicBoolean(true)
            backend.declaredMethods
                .filter { it.name == "getAllowNotificationSwitchDisabledByLocalConfig" && it.parameterCount == 0 }
                .forEach { method ->
                    hookE(method).intercept { _ ->
                        if (firstHit.compareAndSet(true, false)) {
                            log(Log.INFO, TAG, "notification center unlocked: brand local config list ignored")
                        }
                        emptyList<String>()
                    }
                }
            deopt(classLoader, "com.oplus.notificationmanager.property.uicontroller.PropertyUIController", listOf("notDisabledByLocalConfig", "getAppsDisabledByConfig"))
            deopt(classLoader, "com.oplus.notificationmanager.viewholder.AppNotificationSettingViewHolder", listOf("isSwitchEnabled"))
            log(Log.INFO, TAG, "notification center scope ready")
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "notification center unlock failed", t)
        }
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        param.setSavedInstanceState(systemClassLoader)
        return true
    }

    override fun onHotReloaded(param: HotReloadedParam) {
        hookedIds.clear()
        deoptimizedCount = 0
        val restoredClassLoader = param.savedInstanceState as? ClassLoader
        if (param.isSystemServer && restoredClassLoader != null) {
            systemClassLoader = restoredClassLoader
            applySystemServer(restoredClassLoader)
        }
        param.oldHookHandles.forEach { handle ->
            if (handle.id !in hookedIds) {
                handle.unhook()
            }
        }
        log(Log.INFO, TAG, "onHotReloaded: reload complete")
    }

    private fun applySystemServer(classLoader: ClassLoader) {
        try {
            deoptimizeSystemServer(classLoader)
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "deoptimize system server failed", t)
        }
        try {
            hookSystemServer(classLoader)
        } catch (t: Throwable) {
            log(Log.ERROR, TAG, "hook system server failed", t)
        }
        log(Log.INFO, TAG, "system server ready: hooks=${hookedIds.size} deoptimized=$deoptimizedCount sdk=${Build.VERSION.SDK_INT}")
    }

    // ------------------------------------------------------------------
    // 反内联: 查询/撤销/申请/写标志/恢复五条链的调用方全环去优化
    // ------------------------------------------------------------------

    private fun deoptimizeSystemServer(classLoader: ClassLoader) {
        when (Build.VERSION.SDK_INT) {
            27 -> {
                deopt(classLoader, "com.android.server.pm.PackageManagerService", PMS_27_CALLERS)
                deopt(classLoader, "com.android.server.pm.DefaultPermissionGrantPolicy", DPGP_CALLERS)
            }
            in 28..30 -> {
                deopt(classLoader, "com.android.server.pm.PackageManagerService", listOf("getPermissionFlags"))
                deopt(classLoader, "com.android.server.pm.permission.PermissionManagerService", PERM_28_34_CALLERS)
                // SDK 28-29: 默认授权策略经 InternalImpl 进程内直调, 该链同样有内联风险
                deopt(classLoader,
                    $$"com.android.server.pm.permission.PermissionManagerService$PermissionManagerInternalImpl", listOf("getPermissionFlagsTEMP"))
                deopt(classLoader, "com.android.server.pm.DefaultPermissionGrantPolicy", DPGP_CALLERS)
            }
            in 31..32 -> {
                deopt(classLoader, "com.android.server.pm.permission.PermissionManagerService", PERM_28_34_CALLERS)
            }
            in 33..34 -> {
                deopt(classLoader, "com.android.server.pm.permission.PermissionManagerService", listOf("getPermissionFlags"))
                deopt(classLoader, "com.android.server.pm.permission.PermissionManagerServiceImpl", PERM_28_34_CALLERS)
            }
            else -> {
                findClassOrNull(classLoader, "com.android.server.permission.access.permission.PermissionService")?.let {
                    deoptimizeMethods(it, KOTLIN_SERVICE_CALLERS)
                }
                findClassOrNull(classLoader, "com.android.server.permission.access.permission.AppIdPermissionPolicy")?.let {
                    deoptimizeMethods(it, KOTLIN_POLICY_CALLERS)
                }
                // binder 壳转发层
                findClassOrNull(classLoader, "com.android.server.pm.permission.PermissionManagerService")?.let {
                    deoptimizeMethods(it, listOf("getPermissionFlags", "getAllPermissionStates", "updatePermissionFlags", "grantRuntimePermission", "revokeRuntimePermission"))
                }
            }
        }
        // 通知重要性锁的同类消费方
        notificationHelperClass(classLoader)?.let {
            deoptimizeMethods(it, listOf("updateNotificationChannel"))
        }
    }

    // ------------------------------------------------------------------
    // Hook: 各版本状态读取汇聚点 + 通知重要性锁
    // ------------------------------------------------------------------

    private fun hookSystemServer(classLoader: ClassLoader) {
        when (Build.VERSION.SDK_INT) {
            27 -> hookPermissionsState(classLoader, "com.android.server.pm.PermissionsState")
            in 28..30 -> hookPermissionsState(classLoader, "com.android.server.pm.permission.PermissionsState")
            in 31..34 -> hookUidPermissionState(classLoader)
            else -> hookKotlinSubsystem(classLoader)
        }
        hookNotificationImportanceLock(classLoader)
    }

    // SDK 27-30: PermissionsState#getPermissionFlags(String, int): int
    private fun hookPermissionsState(classLoader: ClassLoader, className: String) {
        val clazz = findClassOrNull(classLoader, className)
        if (clazz == null) {
            log(Log.WARN, TAG, "class not found: $className")
            return
        }
        methodsMatching(clazz, "getPermissionFlags", String::class.java, Int::class.java).forEach {
            hookFlagStripper(it, API_FIXED_MASK)
        }
    }

    // SDK 31-34: UidPermissionState#getPermissionFlags(String): int
    private fun hookUidPermissionState(classLoader: ClassLoader) {
        val clazz = findClassOrNull(classLoader, "com.android.server.pm.permission.UidPermissionState")
        if (clazz == null) {
            log(Log.WARN, TAG, "UidPermissionState not found")
            return
        }
        methodsMatching(clazz, "getPermissionFlags", String::class.java).forEach {
            hookFlagStripper(it, API_FIXED_MASK)
        }
    }

    // SDK 35+: Kotlin 子系统, 单条双保险 + 整包副本剥位
    private fun hookKotlinSubsystem(classLoader: ClassLoader) {
        val serviceClass = findClassOrNull(classLoader, "com.android.server.permission.access.permission.PermissionService")
        val policyClass = findClassOrNull(classLoader, "com.android.server.permission.access.permission.AppIdPermissionPolicy")
        if (serviceClass == null && policyClass == null) {
            log(Log.ERROR, TAG, "Kotlin permission subsystem not found")
            return
        }
        // 单条汇聚点: 覆盖 deviceId 路由(含虚拟设备)
        serviceClass?.declaredMethods?.filter { it.name == "getPermissionFlagsWithPolicy" }?.forEach {
            hookFlagStripper(it, KOTLIN_FIXED_MASK)
        }
        // 策略层读取点: 同名的两个形态全部覆盖
        policyClass?.declaredMethods?.filter { it.name == "getPermissionFlags" }?.forEach {
            hookFlagStripper(it, KOTLIN_FIXED_MASK)
        }
        // 整包读取: 返回剥位副本, 内部状态零写入
        policyClass?.declaredMethods?.filter { it.name == "getAllPermissionFlags" }?.forEach {
            hookMapStripper(it, KOTLIN_FIXED_MASK)
        }
    }

    // 通知重要性锁: 系统锁与默认应用锁的统一判定点, 短路为未锁定。
    // 该方法为纯查询无副作用, 不调用原实现是安全的; 频道级用户锁不受影响。
    private fun hookNotificationImportanceLock(classLoader: ClassLoader) {
        val helperClass = notificationHelperClass(classLoader)
        if (helperClass == null) {
            log(Log.WARN, TAG, "notification helper not found, importance lock untouched")
            return
        }
        methodsMatching(helperClass, "isImportanceLocked", String::class.java, Int::class.java).forEach { method ->
            val firstHit = AtomicBoolean(true)
            hookE(method).intercept { chain ->
                if (firstHit.compareAndSet(true, false)) {
                    log(
                        Log.INFO,
                        TAG,
                        "importance unlocked: pkg=${chain.getArg(0)} uid=${chain.getArg(1)}"
                    )
                }
                false
            }
        }
    }

    // ------------------------------------------------------------------
    // 通用拦截器
    // ------------------------------------------------------------------

    // 读取原值后剥除固定位, 存储保持原样, 模块禁用即恢复原生锁定态
    private fun hookFlagStripper(method: Method, mask: Int) {
        val firstHit = AtomicBoolean(true)
        hookE(method).intercept(Hooker { chain ->
            val result = chain.proceed()
            val flags = result as? Int ?: return@Hooker result
            val stripped = flags and mask.inv()
            if (stripped != flags && firstHit.compareAndSet(true, false)) {
                log(Log.INFO, TAG, "stripped fixed flags at ${method.name}: 0x${flags.toString(16)} -> 0x${stripped.toString(16)}")
            }
            stripped
        })
    }

    // 整包读取: 构造剥位副本返回, 绝不回写内部状态
    private fun hookMapStripper(method: Method, mask: Int) {
        hookE(method).intercept { chain ->
            val result = chain.proceed()
            val stripped = copyIndexedMapWithStrippedFlags(result, mask)
            stripped ?: result
        }
    }

    // ------------------------------------------------------------------
    // 反射工具
    // ------------------------------------------------------------------

    private fun findClassOrNull(classLoader: ClassLoader, className: String): Class<*>? = try {
        classLoader.loadClass(className)
    } catch (_: ClassNotFoundException) {
        null
    }

    private fun methodsMatching(clazz: Class<*>, name: String, vararg parameterTypes: Class<*>): List<Method> =
        clazz.declaredMethods.filter { method ->
            method.name == name && method.parameterTypes.contentEquals(parameterTypes)
        }

    private fun notificationHelperClass(classLoader: ClassLoader): Class<*>? =
        findClassOrNull(classLoader, "com.android.server.notification.PreferencesHelper")
            ?: findClassOrNull(classLoader, "com.android.server.notification.RankingHelper")

    // 返回的是内部状态容器的直接引用, 因此必须构造副本剥位, 不能原地修改
    private fun copyIndexedMapWithStrippedFlags(map: Any?, mask: Int): Any? {
        if (map == null) return null
        return runCatching {
            val cls = map.javaClass
            val size = cls.getMethod("size").invoke(map) as Int
            val keyAt = cls.getMethod("keyAt", Int::class.java)
            val valueAt = cls.getMethod("valueAt", Int::class.java)
            val copy = cls.getDeclaredConstructor().newInstance()
            val put = cls.getMethod("put", Any::class.java, Any::class.java)
            for (index in 0 until size) {
                val key = keyAt.invoke(map, index)
                val value = valueAt.invoke(map, index) as Int
                put.invoke(copy, key, value and mask.inv())
            }
            copy
        }.onFailure {
            log(Log.WARN, TAG, "copy IndexedMap failed, raw map passed through", it)
        }.getOrNull()
    }

    // ------------------------------------------------------------------
    // 去优化与 hook 封装
    // ------------------------------------------------------------------

    private fun deopt(classLoader: ClassLoader, className: String, names: List<String>) {
        val clazz = findClassOrNull(classLoader, className)
        if (clazz == null) {
            log(Log.WARN, TAG, "class not found for deoptimize: $className")
            return
        }
        deoptimizeMethods(clazz, names)
    }

    private fun hookE(executable: Executable): HookBuilder {
        val builder = hook(executable)
        if (apiVersion >= 102) {
            val id = executable.toGenericString()
            builder.setId(id)
            hookedIds.add(id)
        }
        return builder
    }

    private fun deoptimizeMethods(clazz: Class<*>, names: List<String>) {
        val nameSet = names.toSet()
        clazz.declaredMethods
            .filter { it.name in nameSet }
            .forEach { method ->
                runCatching { deoptimize(method) }
                    .onSuccess { ok -> if (ok) deoptimizedCount++ }
                    .onFailure { t ->
                        log(Log.WARN, TAG, "deoptimize failed: ${clazz.name}#${method.name}", t)
                    }
            }
    }
}
