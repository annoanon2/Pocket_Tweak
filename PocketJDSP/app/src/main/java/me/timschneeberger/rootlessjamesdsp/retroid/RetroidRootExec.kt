package me.timschneeberger.rootlessjamesdsp.retroid

import android.annotation.SuppressLint
import android.os.IBinder
import android.os.Parcel
import java.nio.charset.Charset

@SuppressLint("DiscouragedPrivateApi", "PrivateApi")
class RetroidRootExec {
    private val binder: IBinder? = runCatching {
        val serviceManager = Class.forName("android.os.ServiceManager")
        val getService = serviceManager.getDeclaredMethod("getService", String::class.java)
        getService.invoke(null, "PServerBinder") as IBinder
    }.getOrNull()

    val available: Boolean
        get() = binder?.isBinderAlive == true

    fun execute(command: String): Result<String?> {
        val b = binder
            ?: return Result.failure(IllegalStateException("Retroid PServerBinder is not available"))

        if (!b.isBinderAlive) {
            return Result.failure(IllegalStateException("Retroid PServerBinder is not responding"))
        }

        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        return try {
            data.writeStringArray(arrayOf(command, "1"))

            val transacted = b.transact(0, data, reply, 0)
            if (!transacted) {
                return Result.failure(
                    IllegalStateException("Retroid PServerBinder rejected the Binder transaction")
                )
            }

            val response = reply.createByteArray()
                ?.toString(Charset.defaultCharset())
                ?.trim()
                ?.takeUnless { it == "null" }

            pServerVendorError(response)?.let { message ->
                return Result.failure(IllegalStateException(message))
            }

            Result.success(response)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            data.recycle()
            reply.recycle()
        }
    }

    /**
     * Verify that PServer is genuinely transactable from this app UID.
     *
     * Binder presence alone is not sufficient: some firmware versions publish
     * PServerBinder but reject third-party transactions. "true" is a harmless shell
     * no-op and is therefore safe as a real round-trip probe. A successful no-op may
     * legitimately return no stdout.
     */
    fun probePrivilegedAccess(): Result<String> {
        if (!available) {
            return Result.failure(
                IllegalStateException(
                    "Retroid PServerBinder is unavailable. A compatible Retroid stock firmware " +
                        "with the privileged PServer service is required."
                )
            )
        }

        return execute("true").fold(
            onSuccess = { response ->
                Result.success(
                    response?.takeIf { it.isNotBlank() }
                        ?: "PServer privileged command path is available"
                )
            },
            onFailure = { error ->
                Result.failure(error)
            }
        )
    }

    private fun pServerVendorError(response: String?): String? {
        val text = response?.trim().orEmpty()
        if (text.isEmpty()) return null

        val cannotLaunch =
            text.contains("Cannot launch application", ignoreCase = true) ||
                text.contains("Please re-download the latest version", ignoreCase = true)

        if (!cannotLaunch) return null

        return "Retroid PServer rejected privileged command execution: ${compact(text)} " +
            "The PServer service exists, but this firmware is blocking this app from using it. " +
            "This is a firmware/PServer compatibility issue, not a JamesDSP preset error."
    }

    private fun compact(text: String): String =
        text.replace(Regex("\\s+"), " ").trim().take(MAX_RESPONSE_LENGTH)

    private companion object {
        private const val MAX_RESPONSE_LENGTH = 300
    }
}
