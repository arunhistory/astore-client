package com.arunhistory.penace.launcher

import com.sun.jna.platform.win32.Advapi32Util
import com.sun.jna.platform.win32.Crypt32Util
import com.sun.jna.platform.win32.Kernel32
import com.sun.jna.platform.win32.WinError
import com.sun.jna.platform.win32.WinReg
import java.io.File
import java.io.RandomAccessFile
import java.nio.channels.FileLock
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import com.sun.jna.Platform as JnaPlatform

/** 20 §3.9 の差し替え口。Windows は本物、Linux（開発・試験）は代わり。 */
interface SecretStore {
    fun protect(data: ByteArray): ByteArray

    fun unprotect(data: ByteArray): ByteArray
}

interface Shortcuts {
    fun create(
        slug: String,
        name: String,
    )

    fun remove(name: String)
}

interface SmartAppControl {
    /** 1（有効）のとき true。 */
    fun enabled(): Boolean
}

interface SingleInstance {
    /** 1 つ目なら true（以後この実行が持ち続ける）。 */
    fun acquire(): Boolean
}

interface StartupTask {
    fun enabled(): Boolean?

    fun set(on: Boolean): Boolean
}

class PlatformKit(
    val secrets: SecretStore,
    val shortcuts: Shortcuts,
    val smartAppControl: SmartAppControl,
    val single: SingleInstance,
    val startup: StartupTask,
    val home: File,
) {
    val launcherDir get() = File(home, "launcher").also { it.mkdirs() }

    companion object {
        val isWindows: Boolean get() = JnaPlatform.isWindows()

        val dev: Boolean get() = System.getProperty("penace.dev") == "true"

        fun create(): PlatformKit {
            val home =
                System.getProperty("penace.home")?.let(::File)
                    ?: if (isWindows) {
                        File(System.getenv("LOCALAPPDATA") ?: error("no LOCALAPPDATA"), "PenACE")
                    } else {
                        File(System.getProperty("user.home"), ".local/share/PenACE")
                    }
            home.mkdirs()
            return if (isWindows) {
                PlatformKit(DpapiStore, WindowsShortcuts, WindowsSmartAppControl, NamedMutex, WindowsStartup, home)
            } else {
                check(dev) { "the launcher runs only on Windows" }
                PlatformKit(DevSecretStore, NoShortcuts(home), NoSmartAppControl, FileLockInstance(home), NoStartup, home)
            }
        }
    }
}

// ---- Windows ----

object DpapiStore : SecretStore {
    // CurrentUser の範囲（CRYPTPROTECT_UI_FORBIDDEN）。
    override fun protect(data: ByteArray): ByteArray = Crypt32Util.cryptProtectData(data, null, 1, "PenACE", null)

    override fun unprotect(data: ByteArray): ByteArray = Crypt32Util.cryptUnprotectData(data, null, 1, null)
}

/** スタートメニューの .lnk。中身は「ランチャー --launch <slug>」。PowerShell の COM を使い、値は環境変数で渡す（文字列の埋め込みはしない）。 */
object WindowsShortcuts : Shortcuts {
    private fun folder(): File =
        File(System.getenv("APPDATA") ?: error("no APPDATA"), "Microsoft\\Windows\\Start Menu\\Programs\\PenACE.oc").also { it.mkdirs() }

    private fun launcherExe(): String = ProcessHandle.current().info().command().orElseThrow()

    private fun safe(name: String) = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim().take(80).ifEmpty { "app" }

    override fun create(
        slug: String,
        name: String,
    ) {
        require(slug.matches(Regex("[a-z0-9-]{1,64}")))
        val script =
            "\$s=(New-Object -ComObject WScript.Shell).CreateShortcut(\$env:PENACE_LNK);" +
                "\$s.TargetPath=\$env:PENACE_EXE;\$s.Arguments=\$env:PENACE_ARGS;\$s.Save()"
        val pb = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script)
        pb.environment()["PENACE_LNK"] = File(folder(), safe(name) + ".lnk").path
        pb.environment()["PENACE_EXE"] = launcherExe()
        pb.environment()["PENACE_ARGS"] = "--launch $slug"
        pb.redirectErrorStream(true).start().waitFor()
    }

    override fun remove(name: String) {
        File(folder(), safe(name) + ".lnk").delete()
    }
}

object WindowsSmartAppControl : SmartAppControl {
    override fun enabled(): Boolean =
        runCatching {
            Advapi32Util.registryGetIntValue(
                WinReg.HKEY_LOCAL_MACHINE,
                "SYSTEM\\CurrentControlSet\\Control\\CI\\Policy",
                "VerifiedAndReputablePolicyState",
            ) == 1
        }.getOrDefault(false)
}

object NamedMutex : SingleInstance {
    private var handle: Any? = null

    override fun acquire(): Boolean {
        val h = Kernel32.INSTANCE.CreateMutex(null, true, "Local\\PenACE.Launcher")
        val first = Kernel32.INSTANCE.GetLastError() != WinError.ERROR_ALREADY_EXISTS
        if (first) handle = h else Kernel32.INSTANCE.CloseHandle(h)
        return first
    }
}

/** MSIX の windows.startupTask（TaskId=PenaceLauncher）を WinRT で切り替える。失敗したら null／false。 */
object WindowsStartup : StartupTask {
    private fun ps(body: String): String? =
        runCatching {
            val script =
                "Add-Type -AssemblyName System.Runtime.WindowsRuntime;" +
                    "\$a=([System.WindowsRuntimeSystemExtensions].GetMethods()|?{\$_.Name -eq 'AsTask' -and \$_.GetParameters().Count -eq 1 -and \$_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0];" +
                    "function W(\$op,\$t){\$x=\$a.MakeGenericMethod(\$t).Invoke(\$null,@(\$op));\$x.Wait();\$x.Result};" +
                    "\$T=[Windows.ApplicationModel.StartupTask,Windows.ApplicationModel,ContentType=WindowsRuntime];" +
                    "\$S=[Windows.ApplicationModel.StartupTaskState,Windows.ApplicationModel,ContentType=WindowsRuntime];" +
                    "\$k=W (\$T::GetAsync('PenaceLauncher')) \$T;" + body
            val p = ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script).redirectErrorStream(true).start()
            val out = p.inputStream.readBytes().toString(Charsets.UTF_8).trim()
            if (p.waitFor() == 0) out.lines().lastOrNull()?.trim() else null
        }.getOrNull()

    override fun enabled(): Boolean? =
        when (ps("\$k.State.ToString()")) {
            "Enabled", "EnabledByPolicy" -> true
            "Disabled", "DisabledByUser", "DisabledByPolicy" -> false
            else -> null
        }

    override fun set(on: Boolean): Boolean =
        if (on) {
            ps("(W (\$k.RequestEnableAsync()) \$S).ToString()") in setOf("Enabled", "EnabledByPolicy")
        } else {
            ps("\$k.Disable();'Disabled'") == "Disabled"
        }
}

// ---- Linux（開発・試験。本番では使えない：PlatformKit.create が penace.dev を要求） ----

object DevSecretStore : SecretStore {
    override fun protect(data: ByteArray): ByteArray {
        check(PlatformKit.dev)
        return data
    }

    override fun unprotect(data: ByteArray): ByteArray {
        check(PlatformKit.dev)
        return data
    }
}

class NoShortcuts(private val home: File) : Shortcuts {
    private val log get() = File(home, "launcher/shortcuts.log")

    override fun create(
        slug: String,
        name: String,
    ) = log.appendText("create $slug\n")

    override fun remove(name: String) = log.appendText("remove\n")
}

object NoSmartAppControl : SmartAppControl {
    override fun enabled() = System.getProperty("penace.dev.sac") == "1"
}

class FileLockInstance(private val home: File) : SingleInstance {
    private var lock: FileLock? = null

    override fun acquire(): Boolean {
        val channel = RandomAccessFile(File(home, "launcher.lock"), "rw").channel
        lock = runCatching { channel.tryLock() }.getOrNull()
        return lock != null
    }
}

object NoStartup : StartupTask {
    private var state = true

    override fun enabled() = state

    override fun set(on: Boolean): Boolean {
        state = on
        return true
    }
}

/** 書き換えは一時ファイルに書いてから名前を変える（途中で落ちても壊れない）。 */
object AtomicFile {
    fun write(
        file: File,
        bytes: ByteArray,
    ) {
        file.parentFile.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeBytes(bytes)
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
