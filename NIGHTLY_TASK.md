Wave 8 (UI Wiring):
1. Вмонтировать GlobalMiniPlayerBar в NetzgramNavHost / ChatScreen, StickerPackBottomSheet по тапу на стикер, AudioMessageContent для MessageBody.Audio.
2. Подключить ChatProfileSharedMediaSection в ChatProfileScreen, ComposerAssistPanels в композер ChatScreen и реальные onVote/onRetractVote для NetzPollCard.
3. Подключить GhostModeBottomSheet и GlobalSearchResultsSection в ChatsScreen, AppearanceScreen и StorageScreen в SettingsScreen / NetzgramNavHost, VaultEditDiffView в VaultScreen.
4. Довести `./gradlew :app:assembleDebug testDebugUnitTest --console=plain` до 100% зелёной сборки и тестов.
