package com.netzgram.core.database

import com.netzgram.core.model.NetzCoreCategory
import com.netzgram.core.model.NetzCoreFeatureDescriptor
import com.netzgram.core.model.NetzCoreFeatureIds
import com.netzgram.core.model.NetzCoreFeatureState
import com.netzgram.core.model.NetzCoreInterceptor
import com.netzgram.core.model.NetzCoreRegistry
import com.netzgram.core.model.NetzSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class NetzCoreRegistryImpl(
    private val settingsRepository: NetzSettingsRepository,
    private val externalScope: CoroutineScope,
) : NetzCoreRegistry {

    private val lock = Any()
    private val interceptors = LinkedHashMap<String, NetzCoreInterceptor>()
    private val enabledStates = HashMap<String, Boolean>()

    private val _features = MutableStateFlow<List<NetzCoreFeatureState>>(emptyList())
    override val features: StateFlow<List<NetzCoreFeatureState>> = _features.asStateFlow()

    init {
        register(GhostReadInterceptor())
        register(SilentTypingInterceptor())
        register(AntiDeleteVaultInterceptor())
        register(GhostOnlineInterceptor())
        register(HideViewCountsInterceptor())
    }

    override fun register(interceptor: NetzCoreInterceptor) {
        val featureId = interceptor.descriptor.id
        synchronized(lock) {
            interceptors[featureId] = interceptor
            if (!enabledStates.containsKey(featureId)) {
                enabledStates[featureId] = false
            }
            publishLocked()
        }
        externalScope.launch {
            val persisted = settingsRepository.isCoreFeatureEnabled(featureId, defaultValue = false)
            synchronized(lock) {
                if (interceptors.containsKey(featureId)) {
                    enabledStates[featureId] = persisted
                    publishLocked()
                }
            }
        }
    }

    override suspend fun setFeatureEnabled(featureId: String, enabled: Boolean) {
        settingsRepository.setCoreFeatureEnabled(featureId, enabled)
        synchronized(lock) {
            enabledStates[featureId] = enabled
            publishLocked()
        }
    }

    override suspend fun shouldSendReadReceipt(chatId: Long, messageIds: LongArray): Boolean {
        val snapshot = snapshotInterceptors()
        for (interceptor in snapshot) {
            val enabled = resolveEnabledState(interceptor.descriptor.id)
            if (!interceptor.onBeforeSendReadReceipt(chatId, messageIds, enabled)) {
                return false
            }
        }
        return true
    }

    override suspend fun shouldSendTypingAction(chatId: Long): Boolean {
        val snapshot = snapshotInterceptors()
        for (interceptor in snapshot) {
            val enabled = resolveEnabledState(interceptor.descriptor.id)
            if (!interceptor.onBeforeSendTypingAction(chatId, enabled)) {
                return false
            }
        }
        return true
    }

    override suspend fun shouldApplyRemoteDelete(chatId: Long, messageIds: LongArray): Boolean {
        val snapshot = snapshotInterceptors()
        for (interceptor in snapshot) {
            val enabled = resolveEnabledState(interceptor.descriptor.id)
            if (!interceptor.onBeforeProcessRemoteDelete(chatId, messageIds, enabled)) {
                return false
            }
        }
        return true
    }

    override suspend fun shouldSendOnlineStatus(): Boolean {
        val snapshot = snapshotInterceptors()
        for (interceptor in snapshot) {
            val enabled = resolveEnabledState(interceptor.descriptor.id)
            if (!interceptor.onBeforeSendOnlineStatus(enabled)) {
                return false
            }
        }
        return true
    }

    override suspend fun shouldMarkPostViewed(chatId: Long, messageIds: LongArray): Boolean {
        val snapshot = snapshotInterceptors()
        for (interceptor in snapshot) {
            val enabled = resolveEnabledState(interceptor.descriptor.id)
            if (!interceptor.onBeforeMarkPostViewed(chatId, messageIds, enabled)) {
                return false
            }
        }
        return true
    }

    private fun snapshotInterceptors(): List<NetzCoreInterceptor> = synchronized(lock) {
        interceptors.values.toList()
    }

    private suspend fun resolveEnabledState(featureId: String): Boolean {
        val cached = synchronized(lock) { enabledStates[featureId] }
        if (cached != null) {
            return cached
        }
        val persisted = settingsRepository.isCoreFeatureEnabled(featureId, defaultValue = false)
        synchronized(lock) {
            enabledStates[featureId] = persisted
            publishLocked()
        }
        return persisted
    }

    private fun publishLocked() {
        _features.value = interceptors.values.map { interceptor ->
            NetzCoreFeatureState(
                descriptor = interceptor.descriptor,
                enabled = enabledStates[interceptor.descriptor.id] ?: false,
            )
        }
    }

    private class GhostReadInterceptor : NetzCoreInterceptor {
        override val descriptor = NetzCoreFeatureDescriptor(
            id = NetzCoreFeatureIds.GHOST_READ_MODE,
            title = "Ghost Read Mode",
            description = "Read incoming messages without sending read receipts to Telegram servers.",
            category = NetzCoreCategory.STEALTH,
            isAvailable = true,
            badge = "STEALTH",
        )

        override suspend fun onBeforeSendReadReceipt(
            chatId: Long,
            messageIds: LongArray,
            enabled: Boolean,
        ): Boolean = !enabled
    }

    private class SilentTypingInterceptor : NetzCoreInterceptor {
        override val descriptor = NetzCoreFeatureDescriptor(
            id = NetzCoreFeatureIds.SILENT_TYPING,
            title = "Silent Typing",
            description = "Hide typing, recording, and upload status indicators from other users.",
            category = NetzCoreCategory.PRIVACY,
            isAvailable = true,
            badge = "PRIVACY",
        )

        override suspend fun onBeforeSendTypingAction(
            chatId: Long,
            enabled: Boolean,
        ): Boolean = !enabled
    }

    private class AntiDeleteVaultInterceptor : NetzCoreInterceptor {
        override val descriptor = NetzCoreFeatureDescriptor(
            id = NetzCoreFeatureIds.ANTI_DELETE_VAULT,
            title = "Anti-Delete Vault",
            description = "Preserve remotely deleted messages in the local Room archive.",
            category = NetzCoreCategory.ARCHIVE,
            isAvailable = true,
            badge = "VAULT",
        )

        override suspend fun onBeforeProcessRemoteDelete(
            chatId: Long,
            messageIds: LongArray,
            enabled: Boolean,
        ): Boolean = !enabled
    }

    private class GhostOnlineInterceptor : NetzCoreInterceptor {
        override val descriptor = NetzCoreFeatureDescriptor(
            id = NetzCoreFeatureIds.GHOST_ONLINE,
            title = "Ghost Online (Freeze)",
            description = "Freeze your online presence and suppress sending active status to Telegram servers.",
            category = NetzCoreCategory.STEALTH,
            isAvailable = true,
            badge = "GHOST",
        )

        override suspend fun onBeforeSendOnlineStatus(enabled: Boolean): Boolean = !enabled
    }

    private class HideViewCountsInterceptor : NetzCoreInterceptor {
        override val descriptor = NetzCoreFeatureDescriptor(
            id = NetzCoreFeatureIds.HIDE_VIEW_COUNTS,
            title = "Hide Post & Story Views",
            description = "Suppress sending channel post view counts and story read acknowledgements.",
            category = NetzCoreCategory.PRIVACY,
            isAvailable = true,
            badge = "STEALTH",
        )

        override suspend fun onBeforeMarkPostViewed(
            chatId: Long,
            messageIds: LongArray,
            enabled: Boolean,
        ): Boolean = !enabled
    }
}
