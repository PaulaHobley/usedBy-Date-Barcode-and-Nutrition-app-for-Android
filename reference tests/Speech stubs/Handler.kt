package android.os
class Looper { companion object { fun getMainLooper() = Looper() } }
class Handler(looper: Looper) {
    fun post(runnable: Runnable) { tasks.add(Task(this, now, runnable)) }
    fun postDelayed(runnable: Runnable, delay: Long) { tasks.add(Task(this, now + delay, runnable)) }
    fun removeCallbacksAndMessages(token: Any?) { tasks.removeAll { it.owner === this } }
    companion object {
        private data class Task(val owner: Handler, val at: Long, val run: Runnable)
        private val tasks = mutableListOf<Task>()
        private var now = 0L
        fun advance(ms: Long = 0) {
            val end = now + ms
            while (true) {
                val next = tasks.filter { it.at <= end }.minByOrNull { it.at } ?: break
                tasks.remove(next); now = next.at; next.run.run()
            }
            now = end
        }
    }
}
