package com.github.avbox.osc.data

import com.github.avbox.osc.bean.VodInfo
import com.github.avbox.osc.data.settings.UiSettingsStore
import com.github.avbox.osc.util.KV
import com.github.avbox.osc.util.AppLog
import com.github.avbox.osc.util.MD5
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking

object WatchProgressStore {

    private const val WRITER_THREAD_NAME = "vod-progress-writer"

    private val writer: ExecutorService by lazy {
        Executors.newSingleThreadExecutor { runnable -> Thread(runnable, WRITER_THREAD_NAME) }
    }

    private val cache: CacheRepository by lazy { AppGraph.cacheRepository }

    private val indexLock = Any()

    private val lastDurations = ConcurrentHashMap<String, Long>()

    private const val TRIM_INTERVAL_MS = 60_000L

    private var lastTrimAt = 0L

    private val discardedKeys: MutableSet<String> = HashSet()

    private fun submit(task: suspend () -> Unit): Boolean {
        return try {
            writer.execute {
                try {
                    runBlocking { task() }
                } catch (th: Throwable) {
                    AppLog.e("WatchProgressStore", "echo-progress write failed: " + th, th)
                }
            }
            true
        } catch (th: Throwable) {
            AppLog.e("WatchProgressStore", "echo-progress submit failed: " + th, th)
            false
        }
    }

    suspend fun <T> submitAndAwait(block: suspend () -> T): T {
        val result = CompletableDeferred<T>()
        val accepted = submit {
            try {
                result.complete(block())
            } catch (th: Throwable) {
                result.completeExceptionally(th)
            }
        }
        if (!accepted) result.completeExceptionally(IllegalStateException("echo-progress queue rejected"))
        return result.await()
    }

    @JvmStatic
    fun ownerOf(sourceKey: String?, vodId: String?): String? {
        if (sourceKey.isNullOrEmpty() || vodId.isNullOrEmpty()) return null
        return sourceKey + "|" + vodId
    }

    @JvmStatic
    fun ownerOf(vod: VodInfo?): String? {
        if (vod == null) return null
        return ownerOf(vod.sourceKey, vod.id)
    }

    @JvmStatic
    fun save(owner: String?, progressKey: String?, positionMs: Long, durationMs: Long): Boolean {
        if (progressKey.isNullOrEmpty()) return false
        if (positionMs <= 0) {
            clear(owner, progressKey)
            return false
        }
        if (isDiscarded(progressKey)) {
            AppLog.d("WatchProgressStore", "echo-progress save dropped (discarded) pos=" + positionMs + " key=" + progressKey)
            return false
        }
        if (UiSettingsStore.current.incognito) {
            AppLog.d("WatchProgressStore", "echo-progress save dropped (incognito) pos=" + positionMs)
            return false
        }
        val resolvedDuration = resolveDuration(owner, durationMs)
        if (WatchProgressRules.decide(positionMs, resolvedDuration) == WatchDecision.SKIP) {
            AppLog.d("WatchProgressStore", "echo-progress save dropped (skip) pos=" + positionMs + " dur=" + resolvedDuration)
            return false
        }
        AppLog.d("WatchProgressStore", "echo-progress save pos=" + positionMs + " dur=" + resolvedDuration + " key=" + progressKey)
        return submit {
            if (isDiscarded(progressKey) || UiSettingsStore.current.incognito) return@submit
            cache.save(md5(progressKey), positionMs)
            remember(owner, progressKey)
        }
    }

    @JvmStatic
    fun canRecord(progressKey: String?): Boolean {
        if (progressKey.isNullOrEmpty()) return false
        if (UiSettingsStore.current.incognito) return false
        return !isDiscarded(progressKey)
    }

    @JvmStatic
    fun noteDuration(owner: String?, durationMs: Long) {
        if (owner.isNullOrEmpty() || durationMs <= 0) return
        synchronized(indexLock) { lastDurations[owner] = durationMs }
    }

    @JvmStatic
    fun durationOf(owner: String?): Long {
        if (owner.isNullOrEmpty()) return 0L
        synchronized(indexLock) { return lastDurations[owner] ?: 0L }
    }

    private fun resolveDuration(owner: String?, durationMs: Long): Long {
        if (durationMs > 0) return durationMs
        if (owner.isNullOrEmpty()) return 0L
        synchronized(indexLock) { return lastDurations[owner] ?: 0L }
    }

    @JvmStatic
    fun clear(owner: String?, progressKey: String?, discard: Boolean = false) {
        if (progressKey.isNullOrEmpty()) return
        submit {
            cache.delete(md5(progressKey), 0L)
            forget(owner, progressKey)
            if (discard) {
                synchronized(indexLock) { discardedKeys.add(md5(progressKey)) }
            }
        }
    }

    @JvmStatic
    fun inherit(owner: String?, fromKey: String?, toKey: String?, positionMs: Long) {
        if (fromKey.isNullOrEmpty() || toKey.isNullOrEmpty()) return
        if (fromKey == toKey) return
        if (positionMs <= 0) return
        if (UiSettingsStore.current.incognito) return
        if (isDiscarded(toKey)) return
        if (WatchProgressRules.decide(positionMs, 0L) == WatchDecision.SKIP) return
        submit {
            if (isDiscarded(toKey) || UiSettingsStore.current.incognito) return@submit
            if (cache.get(md5(toKey)) != null) return@submit
            cache.save(md5(toKey), positionMs)
            remember(owner, toKey)
        }
    }

    @JvmStatic
    fun clearOwners(owners: Collection<String?>) {
        val targets = LinkedHashSet<String>()
        for (owner in owners) {
            if (!owner.isNullOrEmpty()) targets.add(owner)
        }
        if (targets.isEmpty()) return
        val targetList = targets.toList()
        submit {
            val cleared = ArrayList<String>()
            for (owner in targetList) {
                cleared.addAll(clearTitleLocked(owner))
            }
            discard(cleared)
            AppLog.i("echo-progress clear-owners count=" + targetList.size + " eps=" + cleared.size)
            PlaybackPorts.ports?.discardStartedContentOf(targetList)
            if (cleared.isNotEmpty()) PlaybackPorts.ports?.onProgressKeysCleared(cleared)
            PlaybackProgress.forgetMany(targetList)
            EpisodeTotals.removeMany(targetList)
        }
    }

    @JvmStatic
    fun onPlayStart(progressKey: String?) {
        if (progressKey.isNullOrEmpty()) return
        synchronized(indexLock) { discardedKeys.remove(md5(progressKey)) }
    }

    private fun discard(progressKeys: List<String>) {
        if (progressKeys.isEmpty()) return
        synchronized(indexLock) { progressKeys.forEach { discardedKeys.add(md5(it)) } }
    }

    private fun discardHashed(cacheKeys: List<String>) {
        if (cacheKeys.isEmpty()) return
        synchronized(indexLock) { discardedKeys.addAll(cacheKeys) }
    }

    private fun isDiscarded(progressKey: String): Boolean =
        synchronized(indexLock) { discardedKeys.contains(md5(progressKey)) }

    @JvmStatic
    fun clearAll() {
        submit {
            var titles = 0
            val owners = ArrayList<String>()
            val keys = ArrayList<String>()
            val indexKeys = KV.keys(WatchProgressIndex.KEY_PREFIX).toList()
            for (indexKey in indexKeys) {
                titles++
                val owner = WatchProgressIndex.ownerOf(indexKey)
                owners.add(owner)
                keys.addAll(clearTitleLocked(owner))
            }
            discard(keys)
            PlaybackPorts.ports?.discardStartedContentOf(owners)
            if (keys.isNotEmpty()) PlaybackPorts.ports?.onProgressKeysCleared(keys)
            val stale = cache.clearAllProgress()
            discardHashed(stale)
            AppLog.i("echo-progress clear-all titles=" + titles + " eps=" + keys.size + " stale=" + stale.size)
            PlaybackProgress.forgetAll()
            EpisodeTotals.removeAll()
        }
    }

    private fun takeTitleLocked(owner: String): List<String> {
        val indexKey = WatchProgressIndex.keyOf(owner)
        val eps = WatchProgressIndex.decode(KV.get(indexKey, ""))?.eps.orEmpty()
        eps.forEach { discardedKeys.add(md5(it)) }
        KV.delete(indexKey)
        return eps
    }

    private suspend fun clearTitleLocked(owner: String): List<String> {
        val eps = synchronized(indexLock) { takeTitleLocked(owner) }
        eps.forEach { cache.delete(md5(it), 0L) }
        return eps
    }

    private fun indexEpisodeLocked(owner: String, ep: String): Boolean = synchronized(indexLock) {
        if (discardedKeys.contains(md5(ep))) {
            false
        } else {
            val key = WatchProgressIndex.keyOf(owner)
            KV.put(key, WatchProgressIndex.withEp(KV.get(key, ""), ep, System.currentTimeMillis()))
            true
        }
    }

    private suspend fun remember(owner: String?, ep: String) {
        if (owner.isNullOrEmpty()) return
        if (!indexEpisodeLocked(owner, ep)) return
        trimCapacityLocked(owner)
    }

    private fun forget(owner: String?, ep: String) {
        if (owner.isNullOrEmpty()) return
        synchronized(indexLock) {
            val key = WatchProgressIndex.keyOf(owner)
            val payload = WatchProgressIndex.withoutEp(KV.get(key, ""), ep)
            if (payload == null) KV.delete(key) else KV.put(key, payload)
        }
    }

    private suspend fun trimCapacityLocked(justSavedOwner: String) {
        val now = System.currentTimeMillis()
        if (now - lastTrimAt < TRIM_INTERVAL_MS) return
        lastTrimAt = now
        val indexKeys = KV.keys(WatchProgressIndex.KEY_PREFIX)
        val entries = ArrayList<Pair<String, Long>>(indexKeys.size)
        for (key in indexKeys) {
            val owner = WatchProgressIndex.ownerOf(key)
            entries.add(owner to (WatchProgressIndex.decode(KV.get(key, ""))?.at ?: 0L))
        }
        val keep = entries.mapTo(HashSet(entries.size + 1)) { it.first }
        val currentOwner = PlaybackPorts.ports?.currentVod()?.let { ownerOf(it) }
        if (!currentOwner.isNullOrEmpty()) keep.add(currentOwner)
        PlaybackProgress.retain(keep)
        EpisodeTotals.retain(keep)
        val evicted = WatchProgressIndex.pickEvictions(entries, WatchProgressIndex.MAX_TITLES)
            .filter { it != justSavedOwner && it != currentOwner }
        if (evicted.isEmpty()) return
        PlaybackPorts.ports?.discardStartedContentOf(evicted)
        for (owner in evicted) {
            val keys = clearTitleLocked(owner)
            discard(keys)
            AppLog.i("echo-progress evict owner=" + owner + " eps=" + keys.size)
            PlaybackProgress.forget(owner)
            EpisodeTotals.remove(owner)
        }
    }

    private fun md5(key: String): String = requireNotNull(MD5.string2MD5(key)) { "md5 of progress key failed" }
}
