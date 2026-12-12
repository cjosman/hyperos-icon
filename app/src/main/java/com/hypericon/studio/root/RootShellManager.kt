package com.hypericon.studio.root

import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

enum class RootStatus {
    CHECKING,
    GRANTED,
    DENIED
}

data class ShellResult(
    val out: List<String>,
    val err: List<String>,
    val code: Int,
    val isSuccess: Boolean
)

interface RootCommandExecutor {
    suspend fun isRootGranted(): Boolean
    suspend fun exec(cmd: String): ShellResult
}

class RootShellManager : RootCommandExecutor {

    private val _rootStatus = MutableStateFlow(RootStatus.CHECKING)
    val rootStatus: StateFlow<RootStatus> = _rootStatus.asStateFlow()

    override suspend fun isRootGranted(): Boolean = withContext(Dispatchers.IO) {
        _rootStatus.value = RootStatus.CHECKING
        val granted = runCatching {
            val cached = Shell.getCachedShell()
            if (cached != null && !cached.isRoot) {
                cached.close()
            }
            Shell.getShell().isRoot
        }.getOrDefault(false)
        _rootStatus.value = if (granted) RootStatus.GRANTED else RootStatus.DENIED
        granted
    }

    override suspend fun exec(cmd: String): ShellResult = withContext(Dispatchers.IO) {
        runCatching {
            val result = Shell.cmd(cmd).exec()
            ShellResult(
                out = result.out,
                err = result.err,
                code = result.code,
                isSuccess = result.isSuccess
            )
        }.getOrElse { error ->
            ShellResult(
                out = emptyList(),
                err = listOf(error.message ?: "Root command execution failed"),
                code = -1,
                isSuccess = false
            )
        }
    }
}
