package com.netzgram.core.database

import com.netzgram.core.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetzCoreRegistryTest {

    private class FakeNetzSettingsRepository : NetzSettingsRepository {
        private val _appearance = MutableStateFlow(AppearanceSettings())
        override val appearance: StateFlow<AppearanceSettings> = _appearance.asStateFlow()

        private val featureFlags = mutableMapOf<String, Boolean>()

        override suspend fun updateAccent(accent: EmeraldAccent) {}
        override suspend fun updateDensity(density: ChatDensity) {}
        override suspend fun updateBubbleCornerRadius(radiusDp: Int) {}
        override suspend fun updateFontScale(scale: Float) {}
        override suspend fun updateTrueAmoled(enabled: Boolean) {}
        override suspend fun updateStickerSize(sizeDp: Int) {}
        override suspend fun updateShowTimeWithSeconds(enabled: Boolean) {}
        override suspend fun updateHidePhoneNumber(enabled: Boolean) {}
        override suspend fun updateDoubleTapAction(action: DoubleTapAction) {}
        override suspend fun updateDisableNextVoiceAutoplay(disabled: Boolean) {}
        override suspend fun updateCompactMessageMenu(compact: Boolean) {}
        override suspend fun updateAutoCacheClear(interval: AutoCacheClearInterval) {}
        override suspend fun updateVideoNoteQuality(quality: VideoNoteQuality) {}
        override suspend fun setChatLocked(chatId: Long, locked: Boolean) {}
        override suspend fun setChatLockPin(pin: String?) {}
        override fun verifyChatLockPin(pin: String): Boolean = true

        override suspend fun isCoreFeatureEnabled(featureId: String, defaultValue: Boolean): Boolean {
            return featureFlags[featureId] ?: defaultValue
        }

        override suspend fun setCoreFeatureEnabled(featureId: String, enabled: Boolean) {
            featureFlags[featureId] = enabled
        }

        override suspend fun getCacheStats(): CacheStats = CacheStats()
        override suspend fun clearCache(): AppResult<Unit> = AppResult.Success(Unit)
    }

    private lateinit var settingsRepository: FakeNetzSettingsRepository
    private val testDispatcher = StandardTestDispatcher()
    private val testScope = TestScope(testDispatcher)
    private lateinit var registry: NetzCoreRegistryImpl

    @Before
    fun setUp() {
        settingsRepository = FakeNetzSettingsRepository()
        registry = NetzCoreRegistryImpl(settingsRepository, testScope)
    }

    @Test
    fun testDefaultStateAllFeaturesDisabled() = testScope.runTest {
        assertTrue(registry.shouldSendReadReceipt(123L, longArrayOf(1L, 2L)))
        assertTrue(registry.shouldSendTypingAction(123L))
        assertTrue(registry.shouldApplyRemoteDelete(123L, longArrayOf(1L, 2L)))
        assertTrue(registry.shouldSendOnlineStatus())
        assertTrue(registry.shouldMarkPostViewed(123L, longArrayOf(1L)))

        val features = registry.features.value
        assertEquals(5, features.size)
        assertTrue(features.all { !it.enabled })
    }

    @Test
    fun testGhostOnlineAndHideViewCounts() = testScope.runTest {
        registry.setFeatureEnabled(NetzCoreFeatureIds.GHOST_ONLINE, true)
        assertFalse(registry.shouldSendOnlineStatus())
        registry.setFeatureEnabled(NetzCoreFeatureIds.HIDE_VIEW_COUNTS, true)
        assertFalse(registry.shouldMarkPostViewed(123L, longArrayOf(1L)))
    }

    @Test
    fun testGhostReadModeEnabling() = testScope.runTest {
        registry.setFeatureEnabled(NetzCoreFeatureIds.GHOST_READ_MODE, true)
        assertFalse(registry.shouldSendReadReceipt(123L, longArrayOf(1L)))
        assertTrue(registry.shouldSendTypingAction(123L))
        assertTrue(registry.shouldApplyRemoteDelete(123L, longArrayOf(1L)))
    }

    @Test
    fun testSilentTypingEnabling() = testScope.runTest {
        registry.setFeatureEnabled(NetzCoreFeatureIds.SILENT_TYPING, true)
        assertFalse(registry.shouldSendTypingAction(123L))
        assertTrue(registry.shouldSendReadReceipt(123L, longArrayOf(1L)))
    }

    @Test
    fun testAntiDeleteVaultEnabling() = testScope.runTest {
        registry.setFeatureEnabled(NetzCoreFeatureIds.ANTI_DELETE_VAULT, true)
        assertFalse(registry.shouldApplyRemoteDelete(123L, longArrayOf(1L)))
        assertTrue(registry.shouldSendReadReceipt(123L, longArrayOf(1L)))
    }

    @Test
    fun testCustomInterceptorRegistration() = testScope.runTest {
        val customId = "custom_test_feature"
        val customInterceptor = object : NetzCoreInterceptor {
            override val descriptor = NetzCoreFeatureDescriptor(
                id = customId,
                title = "Custom",
                description = "Custom test feature",
                category = NetzCoreCategory.EXPERIMENTAL,
            )

            override suspend fun onBeforeSendTypingAction(chatId: Long, enabled: Boolean): Boolean {
                return !enabled
            }
        }

        registry.register(customInterceptor)
        
        val features = registry.features.value
        assertTrue(features.any { it.descriptor.id == customId && !it.enabled })

        assertTrue(registry.shouldSendTypingAction(10L))

        registry.setFeatureEnabled(customId, true)
        assertFalse(registry.shouldSendTypingAction(10L))
    }
}
