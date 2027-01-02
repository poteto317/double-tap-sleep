package dev.doubletapsleep

import java.util.UUID

/**
 * ダブルタップから保存完了までを1件として扱う。壁紙・開始画面・サービスのメインスレッドで共有する。
 * IDを照合するので、取り消した開始要求や古い通知が次の録画に作用しない。
 */
internal class VideoRequests(private val now: () -> Long) {
    private class Pending(val id: String, val deadline: Long, val failed: () -> Unit) {
        var closeActivity: (() -> Unit)? = null
    }

    private class Active(val id: String, var stop: (() -> Unit)?)

    private var pending: Pending? = null
    private var active: Active? = null
    val currentId: String? get() = pending?.id ?: active?.id

    fun reserve(failed: () -> Unit): String {
        check(pending == null && active == null)
        val id = UUID.randomUUID().toString()
        pending = Pending(id, now() + TIMEOUT_MS, failed)
        return id
    }

    fun attach(id: String, closeActivity: () -> Unit): Boolean {
        val request = pending ?: return false
        if (request.id != id || request.closeActivity != null) return false
        if (now() >= request.deadline) {
            cancel(id)
            return false
        }
        request.closeActivity = closeActivity
        return true
    }

    fun canStart(id: String): Boolean {
        val request = pending ?: return false
        return request.id == id && request.closeActivity != null && now() < request.deadline
    }

    fun activate(id: String, stop: () -> Unit): Boolean {
        // 前面への昇格中はメインスレッドのタイマーも待たされる。戻った時点の期限を再確認する。
        if (!canStart(id)) {
            cancel(id)
            return false
        }
        val request = checkNotNull(pending)
        pending = null
        active = Active(id, stop)
        request.closeActivity?.invoke()
        return true
    }

    fun cancel(id: String) {
        val request = pending ?: return
        if (request.id != id) return
        pending = null
        request.closeActivity?.invoke()
        request.failed()
    }

    /** 1回目に録画があれば、2回目までに保存が完了しても、次の動作には使わない。 */
    fun stopOnDoubleTap(firstId: String?): Boolean {
        if (firstId == null) return stop()
        stop(firstId)
        return true
    }

    /** 保存中の再操作も受け取り、次の動作に流さない。 */
    fun stop(id: String? = currentId): Boolean {
        if (id == null) return false
        if (pending?.id == id) {
            cancel(id)
            return true
        }
        val current = active ?: return false
        if (current.id != id) return false
        val stop = current.stop
        current.stop = null
        stop?.invoke()
        return true
    }

    fun complete(id: String) {
        if (active?.id == id) active = null
    }

    companion object {
        const val TIMEOUT_MS = 3_000L
    }
}
