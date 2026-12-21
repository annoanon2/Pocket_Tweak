package me.timschneeberger.rootlessjamesdsp.retroid

import android.content.Context
import java.io.File
import me.timschneeberger.rootlessjamesdsp.BuildConfig

object RetroidSystemPatch {
    fun enable(context: Context): Result<String?> =
        runPatch(context, "support/subscripts/jdsp.setup.sh")

    fun disable(context: Context): Result<String?> =
        runPatch(context, "support/subscripts/jdsp.cleanup.sh")

    private fun runPatch(context: Context, scriptRelativePath: String): Result<String?> {
        return try {
            val root = RetroidAssets.copyToFiles(context)
            val script = File(root, scriptRelativePath)

            if (!script.isFile) {
                return Result.failure(
                    IllegalStateException("Retroid patch payload is missing: ${script.absolutePath}")
                )
            }

            val log = File(context.getExternalFilesDir(null), "retroid-jdsp-lastlog.txt")
            val rootExec = RetroidRootExec()

            rootExec.probePrivilegedAccess().fold(
                onSuccess = {
                    val cmd =
                        "APPLICATION_ID='${BuildConfig.APPLICATION_ID}' sh ${script.absolutePath} " +
                            "${root.absolutePath} > ${log.absolutePath} 2>&1"
                    rootExec.execute(cmd)
                },
                onFailure = { error ->
                    Result.failure(
                        IllegalStateException(
                            "Retroid privileged access check failed: " +
                                (error.message ?: error.javaClass.simpleName),
                            error
                        )
                    )
                }
            )
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }
}
