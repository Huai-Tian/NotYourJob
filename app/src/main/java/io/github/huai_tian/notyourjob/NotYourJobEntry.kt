package io.github.huai_tian.notyourjob

import android.os.Build
import android.util.Log
import io.github.libxposed.api.XposedInterface.HookBuilder
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.HotReloadedParam
import io.github.libxposed.api.XposedModuleInterface.HotReloadingParam
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import java.lang.reflect.Executable

private const val TAG = "NotYourJob"

class NotYourJobEntry : XposedModule() {
    private var systemClassLoader: ClassLoader? = null
    private val hookedIds = mutableSetOf<String>()

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        log(Log.INFO, TAG, "onModuleLoaded: process=${param.processName}")
    }

    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        val classLoader = param.classLoader
        systemClassLoader = classLoader
        applySystemServer(classLoader)
    }

    override fun onHotReloading(param: HotReloadingParam): Boolean {
        param.setSavedInstanceState(systemClassLoader)
        log(Log.INFO, TAG, "onHotReloading: allowing hot reload")
        return true
    }

    override fun onHotReloaded(param: HotReloadedParam) {
        hookedIds.clear()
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
        hookSystemServer(classLoader)
    }

    private fun hookSystemServer(classLoader: ClassLoader) {
        when (Build.VERSION.SDK_INT) {
            27 -> {
                // Android 8.1
            }
            in 28..29 -> {
                // Android 9–10
            }
            30 -> {
                // Android 11
            }
            in 31..32 -> {
                // Android 12 / 12L
            }
            in 33..34 -> {
                // Android 13–14
            }
            else -> {
                // Android 15+
            }
        }
    }

    private fun deoptimizeSystemServer(classLoader: ClassLoader) {
        // 按需对存在内联的调用方方法执行 deoptimize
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

    private fun deoptimizeMethods(clazz: Class<*>, vararg names: String) {
        val nameSet = names.toSet()
        clazz.declaredMethods
            .filter { it.name in nameSet }
            .forEach { deoptimize(it) }
    }
}
