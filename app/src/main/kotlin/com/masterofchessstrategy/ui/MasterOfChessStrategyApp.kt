package com.masterofchessstrategy.ui

import com.masterofchessstrategy.engine.ChineseChessRuleRevision
import com.masterofchessstrategy.games.go.data.GoLocalStorage
import com.masterofchessstrategy.games.go.GoStoredRecordRoute
import com.masterofchessstrategy.games.competition_mahjong.learning.CompetitionMahjongLearningRoute
import com.masterofchessstrategy.games.competition_mahjong.learning.RoomCompetitionMahjongLearningProofStore
import com.masterofchessstrategy.games.competition_mahjong.learning.GatedCompetitionMahjongLearningProofStore
import com.masterofchessstrategy.games.competition_mahjong.learning.CompetitionMahjongStorageEpochGate
import com.masterofchessstrategy.games.competition_mahjong.match.play.CompetitionMahjongFormalRoute
import com.masterofchessstrategy.games.competition_mahjong.auto.production.CompetitionMahjongAutoProductionRoute
import com.masterofchessstrategy.games.competition_mahjong.challenge.CompetitionMahjongChallengeProductionRoute
import com.masterofchessstrategy.games.competition_mahjong.challenge.observeCompetitionChallengeRewards
import com.masterofchessstrategy.games.lanzhou_fangqi.data.observeFangqiEndgameRewards
import com.masterofchessstrategy.games.lanzhou_mahjong.endgame.observeLanzhouMahjongEndgameRewards
import com.masterofchessstrategy.games.tiger_goat.endgame.observeTigerGoatEndgameRewards

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.activity.compose.BackHandler
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.masterofchessstrategy.R
import com.masterofchessstrategy.challenge.ChineseChessTimedChallengeViewModel
import com.masterofchessstrategy.challenge.ChineseChessStreakViewModel
import com.masterofchessstrategy.challenge.ChineseChessBlindViewModel
import com.masterofchessstrategy.challenge.ChineseChessAssessmentViewModel
import com.masterofchessstrategy.challenge.PreparedTimedChallenge
import com.masterofchessstrategy.challenge.PreparedStreakChallenge
import com.masterofchessstrategy.challenge.PreparedBlindChallenge
import com.masterofchessstrategy.challenge.PreparedAssessmentChallenge
import com.masterofchessstrategy.challenge.AssessmentChallengeStateCodec
import com.masterofchessstrategy.challenge.StreakChallengeStateCodec
import com.masterofchessstrategy.challenge.TimedChallengeConfig
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.data.RoomAppSettingsRepository
import com.masterofchessstrategy.data.RoomCompletedGameSessionRepository
import com.masterofchessstrategy.data.CompletedGameCommitResult
import com.masterofchessstrategy.data.RoomGameRecordRepository
import com.masterofchessstrategy.data.RoomEndgameProgressRepository
import com.masterofchessstrategy.data.RoomLastSelectionRepository
import com.masterofchessstrategy.data.createProductionGameBackupRepository
import com.masterofchessstrategy.games.lanzhou_fangqi.data.FangqiLocalStorage
import com.masterofchessstrategy.games.lanzhou_fangqi.FangqiStoredRecordRoute
import com.masterofchessstrategy.games.lanzhou_fangqi.endgame.FangqiEndgameRoute
import com.masterofchessstrategy.games.tiger_goat.TigerGoatStoredRecordRoute
import com.masterofchessstrategy.data.RoomMatchStatisticsRepository
import com.masterofchessstrategy.data.RoomTutorialProgressRepository
import com.masterofchessstrategy.data.StoredGameMode
import com.masterofchessstrategy.custom.ChineseChessSetupViewModel
import com.masterofchessstrategy.custom.CustomPositionStateCodec
import com.masterofchessstrategy.custom.ChineseChessHandicapConfig
import com.masterofchessstrategy.custom.ChineseChessHandicapViewModel
import com.masterofchessstrategy.custom.PreparedHandicapGame
import com.masterofchessstrategy.custom.PreparedCustomPosition
import com.masterofchessstrategy.engine.BoardPosition
import com.masterofchessstrategy.engine.ChineseChessPiece
import com.masterofchessstrategy.engine.ChineseChessPieceType
import com.masterofchessstrategy.engine.ChineseChessSide
import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameResult
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.engine.NativeChineseChessEngine
import com.masterofchessstrategy.engine.RestoreResult
import com.masterofchessstrategy.endgame.ChineseChessEndgamePackParser
import com.masterofchessstrategy.endgame.ChineseChessEndgameViewModel
import com.masterofchessstrategy.game.ChineseChessFeedback
import com.masterofchessstrategy.game.ChineseChessGameUiState
import com.masterofchessstrategy.game.ChineseChessGameViewModel
import com.masterofchessstrategy.game.ChineseChessBackgroundController
import com.masterofchessstrategy.game.PikafishNetworkProvider
import com.masterofchessstrategy.navigation.AppDestination
import com.masterofchessstrategy.navigation.AppNavigationViewModel
import com.masterofchessstrategy.navigation.HomeGameEntry
import com.masterofchessstrategy.navigation.QuickStartDestination
import com.masterofchessstrategy.navigation.chineseChessDifficulties
import com.masterofchessstrategy.progress.PlayerStatisticsViewModel
import com.masterofchessstrategy.progress.PlayerGrowthSummary
import com.masterofchessstrategy.progress.EndgameRewardTotals
import com.masterofchessstrategy.records.ChineseChessReplayViewModel
import com.masterofchessstrategy.records.GameRecordsViewModel
import com.masterofchessstrategy.records.ChineseChessHighlightPolicy
import com.masterofchessstrategy.opening.ChineseChessOpeningViewModel
import com.masterofchessstrategy.opening.PreparedOpeningAutoPlay
import com.masterofchessstrategy.settings.AppSettingsViewModel
import com.masterofchessstrategy.settings.LocalDataBackupViewModel
import com.masterofchessstrategy.settings.awaitLocalDataWriters
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import com.masterofchessstrategy.tutorial.ChineseChessTutorialViewModel
import com.masterofchessstrategy.tutorial.availableTutorialEndgame
import com.masterofchessstrategy.ui.theme.MocsTheme
import com.masterofchessstrategy.ui.theme.MocsAppWindow

internal const val UNDO_BUTTON_TAG = "undo_button"
internal const val RESTART_BUTTON_TAG = "restart_button"
internal const val STREAK_NEXT_GAME_TAG = "streak_next_game"
internal const val ASSESSMENT_NEXT_GAME_TAG = "assessment_next_game"
internal const val HINT_BUTTON_TAG = "hint_button"
internal const val RESIGN_BUTTON_TAG = "resign_button"
internal const val DRAW_BUTTON_TAG = "draw_button"
internal const val NATURAL_LIMIT_BUTTON_TAG = "natural_limit_button"
internal const val AUTO_PLAY_TOGGLE_TAG = "auto_play_toggle"
internal const val AUTO_PLAY_SPEED_TAG = "auto_play_speed"
internal const val GAME_BACK_BUTTON_TAG = "game_back_button"
internal const val GAME_SETTINGS_BUTTON_TAG = "game_settings_button"

@Composable
fun MasterOfChessStrategyApp() {
    val context = LocalContext.current
    val database = remember(context.applicationContext) { MocsDatabase.getInstance(context) }
    MasterOfChessStrategyApp(database)
}

/** An isolated database can exercise the complete navigation without touching user saves. */
@Composable
internal fun MasterOfChessStrategyApp(database: MocsDatabase, goStorageOverride: GoLocalStorage? = null) {
    MocsAppWindow {
        val navController = rememberNavController()
        val context = LocalContext.current
        val gameWriters = remember(database) { LocalDataWriterRegistry.forDatabase(database) }
        val goStorage = remember(database, context.applicationContext, goStorageOverride) {
            goStorageOverride ?: GoLocalStorage(database, context)
        }
        val fangqiStorage = remember(database) { FangqiLocalStorage.forDatabase(database) }
        val pikafishNetworkProvider = remember(context.applicationContext) {
            PikafishNetworkProvider(context.applicationContext)
        }
        val selectionRepository = remember {
            RoomLastSelectionRepository(database.lastSelectionDao())
        }
        val settingsRepository = remember {
            RoomAppSettingsRepository(database.appSettingsDao())
        }
        val tutorialRepository = remember {
            RoomTutorialProgressRepository(database.tutorialProgressDao())
        }
        val statisticsRepository = remember {
        RoomMatchStatisticsRepository(database)
        }
        val gameRecordRepository = remember {
            RoomGameRecordRepository(database.gameRecordDao())
        }
        val endgamePack = remember(context.applicationContext) {
            ChineseChessEndgamePackParser.loadBundled(context.assets)
        }
        val endgameRepository = remember(database, endgamePack) {
            RoomEndgameProgressRepository(database.endgameProgressDao(), endgamePack)
        }
        val backupRepository = remember(database, endgamePack, goStorage, fangqiStorage) {
            createProductionGameBackupRepository(database, endgamePack, goStorage, fangqiStorage,
                context = context.applicationContext, validateEngineState = ::isValidChineseChessState)
        }
        val navigationFactory = remember(selectionRepository) {
            AppNavigationViewModel.factory(selectionRepository)
        }
        val navigationViewModel: AppNavigationViewModel = viewModel(
            factory = navigationFactory,
        )
        val settingsFactory = remember(settingsRepository) {
            AppSettingsViewModel.factory(settingsRepository)
        }
        val settingsViewModel: AppSettingsViewModel = viewModel(factory = settingsFactory)
        val backupFactory = remember(backupRepository) {
            LocalDataBackupViewModel.factory(backupRepository)
        }
        val backupViewModel: LocalDataBackupViewModel = viewModel(factory = backupFactory)
        var pendingRestoreUri by remember { mutableStateOf<android.net.Uri?>(null) }
        val openBackupDocument = rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            pendingRestoreUri = uri
        }
        val tutorialFactory = remember(tutorialRepository) {
            ChineseChessTutorialViewModel.factory(tutorialRepository)
        }
        val tutorialViewModel: ChineseChessTutorialViewModel = viewModel(
            factory = tutorialFactory,
        )
        val statisticsFactory = remember(statisticsRepository) {
            PlayerStatisticsViewModel.factory(statisticsRepository)
        }
        val statisticsViewModel: PlayerStatisticsViewModel = viewModel(
            factory = statisticsFactory,
        )
        val gameRecordsFactory = remember(gameRecordRepository, settingsViewModel) {
            GameRecordsViewModel.factory(gameRecordRepository) {
                settingsViewModel.uiState.settings.highlightConditionsMask
            }
        }
        val gameRecordsViewModel: GameRecordsViewModel = viewModel(
            factory = gameRecordsFactory,
        )
        val endgameFactory = remember(endgamePack, endgameRepository) {
            ChineseChessEndgameViewModel.factory(endgamePack, endgameRepository)
        }
        val endgameViewModel: ChineseChessEndgameViewModel = viewModel(
            factory = endgameFactory,
        )
        val gameSessionRepository = remember(database, endgamePack, settingsViewModel) {
            RoomCompletedGameSessionRepository(database, endgamePack) { record ->
                ChineseChessHighlightPolicy.matches(record, settingsViewModel.uiState.settings.highlightConditionsMask)
            }
        }
        val refreshCompletion: (CompletedGameCommitResult) -> Unit = { result ->
            statisticsViewModel.loadStatistics()
            gameRecordsViewModel.reload()
            endgameViewModel.refreshAfterCommit(result.endgame)
        }
        val stopDataWriters: suspend () -> Unit = {
            val activeGame = ChineseChessBackgroundController.get(context).game
            awaitLocalDataWriters(
                (gameWriters.snapshot() + listOfNotNull(activeGame, settingsViewModel, navigationViewModel,
                    tutorialViewModel, statisticsViewModel, gameRecordsViewModel, endgameViewModel)).distinct(),
            ) {
                activeGame?.retireBackgroundRuntime()
                navController.navigate(AppDestination.SETTINGS) {
                    popUpTo(AppDestination.HOME)
                    launchSingleTop = true
                }
            }
        }
        val reloadDataOwners: () -> Unit = {
            settingsViewModel.loadSettings()
            navigationViewModel.loadChineseChessSelection()
            tutorialViewModel.loadProgress()
            statisticsViewModel.loadStatistics()
            gameRecordsViewModel.reload()
            endgameViewModel.reload()
        }
        val createBackupDocument = rememberLauncherForActivityResult(
            ActivityResultContracts.CreateDocument("application/octet-stream"),
        ) { uri ->
            if (uri != null) backupViewModel.exportWithBarrier(
                openOutputStream = { context.contentResolver.openOutputStream(uri, "w") },
                beforeExport = stopDataWriters,
                onFinished = reloadDataOwners,
            )
        }
        // A modal also blocks back navigation and settings writes while a document is processed.
        if (backupViewModel.uiState.isWorking) {
            AlertDialog(
                onDismissRequest = {},
                confirmButton = {},
                text = { Text(stringResource(R.string.data_backup_working)) },
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
            )
        }
        val quickStartEntries = if (
            navigationViewModel.chineseChessQuickStartDestination() == null
        ) {
            emptySet()
        } else {
            setOf(HomeGameEntry.CHINESE_CHESS)
        }
        val chineseChessWins = statisticsViewModel.uiState.statistics
            .winsByGameAndDifficulty[GameType.CHINESE_CHESS]
            .orEmpty()
        val difficultyEntries = chineseChessDifficulties(
            tutorialCompleted = tutorialViewModel.uiState.progress.isCompleted,
            winsByDifficulty = chineseChessWins,
        )
        val goEndgameRewards by remember(goStorage) { goStorage.observeEndgameRewards() }
            .collectAsState(initial = EndgameRewardTotals())
        val competitionChallengeRewards by remember(database) { observeCompetitionChallengeRewards(database) }
            .collectAsState(initial = EndgameRewardTotals())
        val fangqiEndgameRewards by remember(database) { observeFangqiEndgameRewards(database) }
            .collectAsState(initial = EndgameRewardTotals())
        val lanzhouEndgameRewards by remember(database) { observeLanzhouMahjongEndgameRewards(database) }
            .collectAsState(initial = EndgameRewardTotals())
        val tigerGoatEndgameRewards by remember(context, database) { observeTigerGoatEndgameRewards(context, database) }
            .collectAsState(initial = EndgameRewardTotals())
        val growthSummary = PlayerGrowthSummary.create(
            statistics = statisticsViewModel.uiState.statistics,
            endgameProgress = endgameViewModel.uiState.progress,
            additionalEndgameRewards = goEndgameRewards + competitionChallengeRewards +
                fangqiEndgameRewards + lanzhouEndgameRewards + tigerGoatEndgameRewards,
        )
        // A restored navigation stack must not create a new game using unloaded defaults.
        if (settingsViewModel.uiState.isLoading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.settings_loading))
            }
            return@MocsAppWindow
        }
        NavHost(
            navController = navController,
            startDestination = AppDestination.HOME,
        ) {
            composable(AppDestination.HOME) {
                HomeScreen(
                    onGameSelected = { entry ->
                        if (entry == HomeGameEntry.CHINESE_CHESS) {
                            navController.navigate(AppDestination.CHINESE_CHESS_MODES)
                        } else if (entry == HomeGameEntry.GO) {
                            navController.navigate(AppDestination.GO_MODES)
                        } else if (entry == HomeGameEntry.LANZHOU_MAHJONG) {
                            navController.navigate(AppDestination.LANZHOU_MAHJONG_MODES)
                        } else if (entry == HomeGameEntry.STANDARD_MAHJONG) {
                            navController.navigate(AppDestination.COMPETITION_MAHJONG_MODES)
                        } else if (entry == HomeGameEntry.LANZHOU_TRADITIONAL) {
                            navController.navigate(AppDestination.LANZHOU_TRADITIONAL_MODES)
                        }
                    },
                    quickStartEntries = quickStartEntries,
                    onQuickStart = { entry ->
                        if (entry == HomeGameEntry.CHINESE_CHESS) {
                            val destination = when (
                                navigationViewModel.chineseChessQuickStartDestination()
                            ) {
                                QuickStartDestination.GAME -> AppDestination.CHINESE_CHESS_GAME
                                QuickStartDestination.DIFFICULTY -> {
                                    AppDestination.CHINESE_CHESS_DIFFICULTY
                                }

                                QuickStartDestination.TUTORIAL -> {
                                    AppDestination.CHINESE_CHESS_TUTORIAL
                                }

                                QuickStartDestination.AI_GAME -> {
                                    val difficulty = navigationViewModel.uiState
                                        .lastChineseChessSelection
                                        ?.difficulty
                                    if (
                                        difficulty != null &&
                                        difficultyEntries.any {
                                            it.difficulty == difficulty && it.isPlayable
                                        }
                                    ) {
                                        AppDestination.chineseChessAiGame(difficulty)
                                    } else {
                                        AppDestination.CHINESE_CHESS_DIFFICULTY
                                    }
                                }

                                QuickStartDestination.AUTO_PLAY_GAME -> {
                                    val difficulty = navigationViewModel.uiState
                                        .lastChineseChessSelection
                                        ?.difficulty
                                    if (
                                        difficulty != null &&
                                        difficultyEntries.any {
                                            it.difficulty == difficulty && it.isPlayable
                                        }
                                    ) {
                                        AppDestination.chineseChessAutoPlayGame(difficulty)
                                    } else {
                                        AppDestination.CHINESE_CHESS_AUTO_PLAY_DIFFICULTY
                                    }
                                }

                                QuickStartDestination.ENDGAME_CATALOG -> {
                                    AppDestination.CHINESE_CHESS_ENDGAMES
                                }

                                QuickStartDestination.CUSTOM_SETUP -> {
                                    AppDestination.CHINESE_CHESS_CUSTOM_SETUP
                                }

                                QuickStartDestination.TIMED_SETUP -> {
                                    AppDestination.CHINESE_CHESS_TIMED_SETUP
                                }

                                QuickStartDestination.STREAK_SETUP -> {
                                    AppDestination.CHINESE_CHESS_STREAK_SETUP
                                }

                                QuickStartDestination.BLIND_SETUP -> {
                                    AppDestination.CHINESE_CHESS_BLIND_SETUP
                                }

                                QuickStartDestination.ASSESSMENT_SETUP -> {
                                    AppDestination.CHINESE_CHESS_ASSESSMENT_SETUP
                                }

                                QuickStartDestination.OPENING_TRAINING -> {
                                    AppDestination.CHINESE_CHESS_OPENINGS
                                }
                                QuickStartDestination.HANDICAP_SETUP -> AppDestination.CHINESE_CHESS_HANDICAP_SETUP

                                QuickStartDestination.MODE_SELECTION -> {
                                    AppDestination.CHINESE_CHESS_MODES
                                }

                                null -> return@HomeScreen
                            }
                            navController.navigate(destination)
                        }
                    },
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                    onRecords = {
                        navController.navigate(AppDestination.GAME_RECORDS) {
                            launchSingleTop = true
                        }
                    },
                    onProfile = {
                        navController.navigate(AppDestination.PROFILE) {
                            launchSingleTop = true
                        }
                    },
                    playerSummary = LocalPlayerSummary(
                        rank = growthSummary.rank.title,
                        wins = statisticsViewModel.uiState.statistics.totalWins,
                        stars = growthSummary.currentRankStars,
                        score = growthSummary.totalScore,
                    ),
                )
            }
            composable(AppDestination.LANZHOU_TRADITIONAL_MODES) {
                LanzhouTraditionalModesScreen(
                    menu = TraditionalGameMenu(listOf(
                        TraditionalGameMenuEntry(
                            "fangqi_local", stringResource(R.string.lanzhou_fangqi_local), LANZHOU_FANGQI_LOCAL_TAG,
                            { navController.navigate(AppDestination.LANZHOU_FANGQI_GAME) },
                        ),
                        TraditionalGameMenuEntry(
                            "fangqi_ai", "方棋人机对弈", LANZHOU_FANGQI_AI_TAG,
                            { navController.navigate(AppDestination.LANZHOU_FANGQI_AI_ENTRY) },
                        ),
                        TraditionalGameMenuEntry(
                            "fangqi_learning", stringResource(R.string.lanzhou_fangqi_learning_entry), LANZHOU_FANGQI_LEARNING_TAG,
                            { navController.navigate(AppDestination.LANZHOU_FANGQI_LEARNING) },
                            TraditionalMenuButtonStyle.OUTLINED,
                        ),
                        TraditionalGameMenuEntry(
                            "fangqi_endgame", "兰州方棋残局", "lanzhou_fangqi_endgame",
                            { navController.navigate(AppDestination.LANZHOU_FANGQI_ENDGAME) },
                            TraditionalMenuButtonStyle.OUTLINED,
                        ),
                        TraditionalGameMenuEntry(
                            "tiger_goat_local", stringResource(R.string.tiger_goat_title), TIGER_GOAT_LOCAL_TAG,
                            { navController.navigate(AppDestination.TIGER_GOAT_LOCAL_GAME) },
                        ),
                    )),
                    onBack = navController::popBackStack,
                )
            }
            composable(AppDestination.LANZHOU_MAHJONG_MODES) { entry ->
                LanzhouMahjongEntryNavigationRoute(database, entry, gameWriters,
                    onLearning = { navController.navigate(AppDestination.LANZHOU_MAHJONG_LEARNING) },
                    onResume = { navController.navigate("lanzhou-mahjong/game/resume") },
                    onNew = { navController.navigate("lanzhou-mahjong/game/new-${it.code}") },
                    onBack = navController::popBackStack,
                    soundEnabled = settingsViewModel.uiState.settings.soundEnabled)
            }
            composable(AppDestination.LANZHOU_MAHJONG_LEARNING) { entry ->
                LanzhouMahjongLearningNavigationRoute(database, entry, gameWriters, navController::popBackStack)
            }
            composable(AppDestination.LANZHOU_MAHJONG_GAME, arguments = listOf(
                navArgument(AppDestination.LANZHOU_MAHJONG_OPEN_ARGUMENT) { type = NavType.StringType },
            )) { entry ->
                LanzhouMahjongPlayNavigationRoute(
                    database, entry, gameWriters,
                    entry.arguments?.getString(AppDestination.LANZHOU_MAHJONG_OPEN_ARGUMENT),
                    onBack = navController::popBackStack,
                    soundEnabled = settingsViewModel.uiState.settings.soundEnabled,
                )
            }
            composable(AppDestination.GO_MODES) {
                GoProductionModesNavigationRoute(
                    storage = goStorage,
                    writers = gameWriters,
                    onBack = navController::popBackStack,
                    onLocalGame = { navController.navigate(AppDestination.GO_LOCAL_GAME) },
                    onLearning = { navController.navigate(AppDestination.GO_TUTORIAL) },
                    onEndgames = { navController.navigate(AppDestination.GO_ENDGAMES) },
                    onOpeningStudy = { navController.navigate(AppDestination.GO_OPENING_STUDY) },
                    onAiGame = { navController.navigate(AppDestination.GO_AI_SETUP) },
                )
            }
            composable(AppDestination.GO_LOCAL_GAME) {
                GoLocalNavigationRoute(goStorage, gameWriters,
                    settingsViewModel.uiState.settings.soundEnabled, settingsViewModel.uiState.settings.gameDurationMinutes,
                    navController::popBackStack)
            }
            composable(AppDestination.GO_AI_SETUP) {
                GoAiSetupNavigationRoute(goStorage, gameWriters,
                    newGameLimitMinutes = settingsViewModel.uiState.settings.gameDurationMinutes,
                    onOpen = { navController.navigate(AppDestination.goAiMatch(it)) },
                    onLearning = { navController.navigate(AppDestination.GO_TUTORIAL) },
                    onBack = navController::popBackStack)
            }
            composable(AppDestination.GO_AI_MATCH, arguments = listOf(
                navArgument(AppDestination.GO_AI_MATCH_ARGUMENT) { type = NavType.StringType },
            )) { entry ->
                GoAiPlayNavigationRoute(goStorage, gameWriters,
                    entry.arguments?.getString(AppDestination.GO_AI_MATCH_ARGUMENT),
                    soundEnabled = settingsViewModel.uiState.settings.soundEnabled, onBack = navController::popBackStack)
            }
            composable(AppDestination.COMPETITION_MAHJONG_MODES) {
                CompetitionMahjongNavigationModesScreen(
                    onBack = navController::popBackStack,
                    onLearning = { navController.navigate(AppDestination.COMPETITION_MAHJONG_TUTORIAL) },
                    onFormal = { viewer -> navController.navigate("competition-mahjong/formal/$viewer") },
                    onAutomatic = { viewer -> navController.navigate(AppDestination.competitionMahjongAuto(viewer, archive = false)) },
                    onAutomaticArchive = { viewer -> navController.navigate(AppDestination.competitionMahjongAuto(viewer, archive = true)) },
                    onChallenge = { navController.navigate(AppDestination.COMPETITION_MAHJONG_CHALLENGE) },
                )
            }
            composable(AppDestination.COMPETITION_MAHJONG_CHALLENGE) {
                CompetitionMahjongChallengeProductionRoute(database, gameWriters,
                    settingsViewModel.uiState.settings.soundEnabled, navController::popBackStack)
            }
            composable(AppDestination.COMPETITION_MAHJONG_FORMAL, arguments = listOf(
                navArgument(AppDestination.COMPETITION_MAHJONG_VIEWER) { type = NavType.IntType },
            )) { entry ->
                val viewer = entry.arguments?.getInt(AppDestination.COMPETITION_MAHJONG_VIEWER)
                if (viewer != null && viewer in 0..3) {
                    CompetitionMahjongFormalRoute(database, viewer, gameWriters,
                        soundEnabled = settingsViewModel.uiState.settings.soundEnabled, onBack = {
                            statisticsViewModel.loadStatistics()
                            navController.popBackStack()
                        })
                }
            }
            composable(AppDestination.COMPETITION_MAHJONG_TUTORIAL) {
                val store = remember(database) {
                    GatedCompetitionMahjongLearningProofStore(
                        RoomCompetitionMahjongLearningProofStore(database, database.competitionMahjongLearningProofDao()),
                        CompetitionMahjongStorageEpochGate.forDatabase(database),
                    )
                }
                CompetitionMahjongLearningRoute(
                    store = store,
                    writers = gameWriters,
                    onBack = navController::popBackStack,
                    onCompleted = { navController.popBackStack() },
                )
            }
            composable(AppDestination.COMPETITION_MAHJONG_AUTO, arguments = listOf(
                navArgument(AppDestination.COMPETITION_MAHJONG_VIEWER) { type = NavType.IntType },
                navArgument(AppDestination.COMPETITION_MAHJONG_ARCHIVE) { type = NavType.BoolType },
            )) { entry ->
                val viewer = entry.arguments?.getInt(AppDestination.COMPETITION_MAHJONG_VIEWER)
                val archive = entry.arguments?.getBoolean(AppDestination.COMPETITION_MAHJONG_ARCHIVE)
                if (viewer != null && viewer in 0..3 && archive != null) {
                    CompetitionMahjongAutoProductionRoute(database, viewer, archive, gameWriters,
                        soundEnabled = settingsViewModel.uiState.settings.soundEnabled,
                        onLearning = {
                            navController.navigate(AppDestination.COMPETITION_MAHJONG_TUTORIAL) {
                                popUpTo(AppDestination.COMPETITION_MAHJONG_MODES)
                            }
                        },
                        onBack = navController::popBackStack,
                    )
                }
            }
            composable(AppDestination.GO_TUTORIAL) {
                GoLearningNavigationRoute(goStorage, gameWriters, navController::popBackStack,
                    onPractice = { navController.navigate(AppDestination.goLessonPractice(it)) })
            }
            composable(AppDestination.GO_ENDGAMES) {
                GoEndgameNavigationRoute(goStorage, gameWriters, navController::popBackStack,
                    soundEnabled = settingsViewModel.uiState.settings.soundEnabled)
            }
            composable(AppDestination.GO_OPENING_STUDY) {
                GoOpeningStudyNavigationRoute(goStorage, gameWriters,
                    soundEnabled = settingsViewModel.uiState.settings.soundEnabled,
                    newGameLimitMinutes = settingsViewModel.uiState.settings.gameDurationMinutes,
                    onOpen = { navController.navigate(AppDestination.goAiMatch(it)) },
                    onBack = navController::popBackStack)
            }
            composable(AppDestination.GO_LESSON_PRACTICE, arguments = listOf(
                navArgument(AppDestination.GO_LESSON_ARGUMENT) { type = NavType.StringType },
                navArgument(AppDestination.GO_PRACTICE_ARGUMENT) { type = NavType.StringType },
            )) { entry ->
                GoLessonPracticeNavigationRoute(goStorage, gameWriters,
                    entry.arguments?.getString(AppDestination.GO_LESSON_ARGUMENT),
                    entry.arguments?.getString(AppDestination.GO_PRACTICE_ARGUMENT), entry.savedStateHandle,
                    navController::popBackStack, soundEnabled = settingsViewModel.uiState.settings.soundEnabled)
            }
            composable(AppDestination.LANZHOU_FANGQI_GAME) { entry ->
                LanzhouFangqiRoute(database, entry, gameWriters, fangqiStorage, navController::popBackStack,
                    soundEnabled = settingsViewModel.uiState.settings.soundEnabled)
            }
            composable(AppDestination.LANZHOU_FANGQI_LEARNING) { entry ->
                LanzhouFangqiLearningNavigationRoute(database, entry, gameWriters, fangqiStorage,
                    navController::popBackStack)
            }
            composable(AppDestination.LANZHOU_FANGQI_ENDGAME) {
                FangqiEndgameRoute(database, settingsViewModel.uiState.settings.soundEnabled, navController::popBackStack)
            }
            composable(AppDestination.LANZHOU_FANGQI_AI_ENTRY) { entry ->
                LanzhouFangqiAiEntryNavigationRoute(database, entry, gameWriters, fangqiStorage,
                    onOpen = { navController.navigate(AppDestination.lanzhouFangqiSavedGame(it.sessionId, it.formal)) },
                    onLearning = { navController.navigate(AppDestination.LANZHOU_FANGQI_LEARNING) },
                    onBack = {
                        statisticsViewModel.loadStatistics()
                        gameRecordsViewModel.reload()
                        navController.popBackStack()
                    }, soundEnabled = settingsViewModel.uiState.settings.soundEnabled)
            }
            composable(AppDestination.LANZHOU_FANGQI_SAVED_GAME, arguments = listOf(
                navArgument(AppDestination.LANZHOU_FANGQI_SAVED_ID) { type = NavType.StringType },
                navArgument(AppDestination.LANZHOU_FANGQI_FORMAL) { type = NavType.IntType },
            )) { entry ->
                LanzhouFangqiSavedNavigationRoute(database, entry, gameWriters, fangqiStorage,
                    entry.arguments?.getString(AppDestination.LANZHOU_FANGQI_SAVED_ID),
                    entry.arguments?.getInt(AppDestination.LANZHOU_FANGQI_FORMAL), onBack = {
                        statisticsViewModel.loadStatistics()
                        gameRecordsViewModel.reload()
                        navController.popBackStack()
                    }, onNextGame = { id ->
                        statisticsViewModel.loadStatistics()
                        gameRecordsViewModel.reload()
                        navController.navigate(AppDestination.lanzhouFangqiSavedGame(id, formal = true)) {
                            popUpTo(entry.destination.id) { inclusive = true }
                        }
                    }, soundEnabled = settingsViewModel.uiState.settings.soundEnabled)
            }
            composable(AppDestination.TIGER_GOAT_LOCAL_GAME) { entry ->
                TigerGoatNavigationRoute(database, entry, gameWriters, navController::popBackStack,
                    soundEnabled = settingsViewModel.uiState.settings.soundEnabled)
            }
            composable(AppDestination.CHINESE_CHESS_MODES) {
                ChineseChessModeScreen(
                    onBack = navController::popBackStack,
                    onLocalGame = {
                        navigationViewModel.recordChineseChessSelection(
                            StoredGameMode.LOCAL_TWO_PLAYER,
                        )
                        navController.navigate(AppDestination.CHINESE_CHESS_GAME)
                    },
                    onAiDifficulty = {
                        navigationViewModel.recordChineseChessSelection(
                            StoredGameMode.HUMAN_VS_AI,
                        )
                        navController.navigate(AppDestination.CHINESE_CHESS_DIFFICULTY)
                    },
                    onAutoPlayDifficulty = {
                        navigationViewModel.recordChineseChessSelection(
                            StoredGameMode.AI_AUTO_PLAY,
                        )
                        navController.navigate(
                            AppDestination.CHINESE_CHESS_AUTO_PLAY_DIFFICULTY,
                        )
                    },
                    onTutorial = {
                        navigationViewModel.recordChineseChessSelection(
                            StoredGameMode.TUTORIAL,
                        )
                        navController.navigate(AppDestination.CHINESE_CHESS_TUTORIAL)
                    },
                    onEndgame = {
                        navigationViewModel.recordChineseChessSelection(
                            StoredGameMode.ENDGAME,
                        )
                        navController.navigate(AppDestination.CHINESE_CHESS_ENDGAMES)
                    },
                    onExtensions = {
                        navController.navigate(AppDestination.CHINESE_CHESS_EXTENSIONS)
                    },
                    onHandicap = { navController.navigate(AppDestination.CHINESE_CHESS_HANDICAP_SETUP) },
                )
            }
            composable(AppDestination.CHINESE_CHESS_HANDICAP_SETUP) {
                val unlocked = difficultyEntries.filter { it.isPlayable }.mapTo(linkedSetOf()) { it.difficulty }
                val factory = remember(gameSessionRepository, unlocked) {
                    ChineseChessHandicapViewModel.factory(gameSessionRepository, unlocked)
                }
                val setup: ChineseChessHandicapViewModel = viewModel(factory = factory)
                LaunchedEffect(setup) { setup.refreshSavedGame() }
                val openGame: (PreparedHandicapGame) -> Unit = { prepared ->
                    navigationViewModel.recordChineseChessSelection(StoredGameMode.HANDICAP, prepared.difficulty)
                    navController.navigate(AppDestination.chineseChessHandicapGame(prepared.difficulty, prepared.variant))
                }
                ChineseChessHandicapScreen(
                    state = setup.uiState,
                    playerSide = if (settingsViewModel.uiState.settings.aiFirstEnabled) ChineseChessSide.BLACK else ChineseChessSide.RED,
                    onBack = navController::popBackStack,
                    onSquareTap = setup::toggleSquare,
                    onPresetSide = setup::selectPresetSide,
                    onPreset = setup::addPreset,
                    onDifficulty = setup::selectDifficulty,
                    onReset = setup::reset,
                    onStart = { setup.prepareNewGame()?.let(openGame) },
                    onContinue = { setup.continueSavedGame()?.let(openGame) },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_HANDICAP_GAME,
                arguments = listOf(
                    navArgument(AppDestination.HANDICAP_DIFFICULTY_ARGUMENT) { type = NavType.IntType },
                    navArgument(AppDestination.HANDICAP_VARIANT_ARGUMENT) { type = NavType.StringType },
                ),
            ) { entry ->
                val difficulty = checkNotNull(Difficulty.entries.firstOrNull {
                    it.code == entry.arguments?.getInt(AppDestination.HANDICAP_DIFFICULTY_ARGUMENT)
                })
                check(difficultyEntries.any { it.difficulty == difficulty && it.isPlayable })
                val variant = checkNotNull(entry.arguments?.getString(AppDestination.HANDICAP_VARIANT_ARGUMENT))
                val initial = remember(variant) { ChineseChessHandicapConfig.initialState(variant) }
                val factory = remember(gameSessionRepository, gameRecordsViewModel, difficulty, variant, settingsViewModel) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository, mode = StoredGameMode.HANDICAP,
                        difficulty = difficulty, initialPositionState = initial, sessionVariantId = variant,
                        aiFirstEnabled = settingsViewModel.uiState.settings.aiFirstEnabled,
                        timeControlMinutes = settingsViewModel.uiState.settings.gameDurationMinutes,
                        onCompletionCommitted = refreshCompletion,
                        engineFactory = { NativeChineseChessEngine(pikafishNetworkProvider::requireNetworkPath) },
                    )
                }
                val game: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(game, settingsViewModel.uiState.settings.soundEnabled)
                ChineseChessGameScreen(
                    state = game.uiState, onSquareTap = game::onSquareTap, onUndo = game::undo,
                    onRetrySave = game::retryTerminalSave,
                    onHint = game::requestHint, onResign = game::resign, onDraw = game::offerOrAcceptDraw,
                    onNaturalLimitClaim = game::claimNaturalLimit,
                    onRestart = { game.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled) },
                    onBack = navController::popBackStack,
                    onSettings = { navController.navigate(AppDestination.SETTINGS) { launchSingleTop = true } },
                )
            }
            composable(AppDestination.CHINESE_CHESS_EXTENSIONS) {
                ChineseChessExtensionsScreen(
                    onBack = navController::popBackStack,
                    onTimedChallenge = {
                        navController.navigate(AppDestination.CHINESE_CHESS_TIMED_SETUP)
                    },
                    onStreakChallenge = {
                        navController.navigate(AppDestination.CHINESE_CHESS_STREAK_SETUP)
                    },
                    onBlindChallenge = {
                        navController.navigate(AppDestination.CHINESE_CHESS_BLIND_SETUP)
                    },
                    onAssessmentChallenge = {
                        navController.navigate(AppDestination.CHINESE_CHESS_ASSESSMENT_SETUP)
                    },
                    onOpeningTraining = {
                        navController.navigate(AppDestination.CHINESE_CHESS_OPENINGS)
                    },
                    onCustomPosition = {
                        navController.navigate(AppDestination.CHINESE_CHESS_CUSTOM_SETUP)
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_OPENINGS) {
                val unlocked = difficultyEntries
                    .filter { it.isPlayable }
                    .mapTo(linkedSetOf()) { it.difficulty }
                val factory = remember(unlocked) {
                    ChineseChessOpeningViewModel.factory(
                        unlockedDifficulties = unlocked,
                        engineFactory = { NativeChineseChessEngine() },
                    )
                }
                val openingViewModel: ChineseChessOpeningViewModel = viewModel(factory = factory)
                val openAutoPlay: (PreparedOpeningAutoPlay) -> Unit = { prepared ->
                    navigationViewModel.recordChineseChessSelection(
                        StoredGameMode.OPENING_AUTO_PLAY,
                        prepared.difficulty,
                    )
                    navController.navigate(
                        AppDestination.chineseChessOpeningAutoPlay(
                            prepared.difficulty,
                            prepared.initialState,
                        ),
                    )
                }
                ChineseChessOpeningScreen(
                    state = openingViewModel.uiState,
                    onBack = navController::popBackStack,
                    onLineSelected = openingViewModel::selectLine,
                    onPrevious = openingViewModel::previous,
                    onNext = openingViewModel::next,
                    onTogglePlayback = openingViewModel::togglePlayback,
                    onSpeedChange = openingViewModel::setSpeed,
                    onDifficultySelected = openingViewModel::selectDifficulty,
                    onStartAutoPlay = {
                        openingViewModel.prepareAutoPlay()?.let(openAutoPlay)
                    },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_OPENING_AUTO_PLAY,
                arguments = listOf(
                    navArgument(AppDestination.OPENING_DIFFICULTY_ARGUMENT) {
                        type = NavType.IntType
                    },
                    navArgument(AppDestination.OPENING_POSITION_ARGUMENT) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val difficultyCode = backStackEntry.arguments
                    ?.getInt(AppDestination.OPENING_DIFFICULTY_ARGUMENT)
                val difficulty = checkNotNull(
                    Difficulty.entries.firstOrNull { it.code == difficultyCode },
                ) { "Unsupported opening auto-play difficulty" }
                check(
                    difficultyEntries.any {
                        it.difficulty == difficulty && it.isPlayable
                    },
                ) { "Opening auto-play difficulty is locked" }
                val encodedPosition = checkNotNull(
                    backStackEntry.arguments?.getString(
                        AppDestination.OPENING_POSITION_ARGUMENT,
                    ),
                )
                val initialPosition = CustomPositionStateCodec.decode(encodedPosition)
                val sessionVariant = CustomPositionStateCodec.sessionVariant(initialPosition)
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    difficulty,
                    encodedPosition,
                    settingsViewModel.uiState.settings,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.OPENING_AUTO_PLAY,
                        difficulty = difficulty,
                        onCompletionCommitted = refreshCompletion,
                        timeControlMinutes =
                            settingsViewModel.uiState.settings.gameDurationMinutes,
                        autoContinueEnabled =
                            settingsViewModel.uiState.settings.autoContinueEnabled,
                        autoContinueGameLimit =
                            settingsViewModel.uiState.settings.autoContinueGameLimit,
                        initialPositionState = initialPosition,
                        sessionVariantId = sessionVariant,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onToggleAutoPlay = gameViewModel::toggleAutoPlayPaused,
                    onAutoPlaySpeedChange = gameViewModel::setAutoPlaySpeed,
                    onAutoPlaySpeedChangeFinished = gameViewModel::persistAutoPlaySpeed,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_ASSESSMENT_SETUP) {
                val factory = remember(gameSessionRepository) {
                    ChineseChessAssessmentViewModel.factory(gameSessionRepository)
                }
                val assessmentViewModel: ChineseChessAssessmentViewModel =
                    viewModel(factory = factory)
                val openChallenge: (PreparedAssessmentChallenge) -> Unit = { prepared ->
                    navigationViewModel.recordChineseChessSelection(
                        StoredGameMode.ASSESSMENT_CHALLENGE,
                        prepared.difficulty,
                    )
                    navController.navigate(
                        AppDestination.chineseChessAssessmentGame(
                            prepared.difficulty,
                            prepared.state,
                        ),
                    )
                }
                ChineseChessAssessmentChallengeScreen(
                    state = assessmentViewModel.uiState,
                    onBack = navController::popBackStack,
                    onStart = { openChallenge(assessmentViewModel.prepareNewChallenge()) },
                    onContinueSaved = {
                        assessmentViewModel.continueSavedChallenge()?.let(openChallenge)
                    },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_ASSESSMENT_GAME,
                arguments = listOf(
                    navArgument(AppDestination.ASSESSMENT_DIFFICULTY_ARGUMENT) {
                        type = NavType.IntType
                    },
                    navArgument(AppDestination.ASSESSMENT_STATE_ARGUMENT) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val difficultyCode = backStackEntry.arguments
                    ?.getInt(AppDestination.ASSESSMENT_DIFFICULTY_ARGUMENT)
                val difficulty = checkNotNull(
                    Difficulty.entries.firstOrNull { it.code == difficultyCode },
                ) { "Unsupported assessment difficulty" }
                val encodedState = checkNotNull(
                    backStackEntry.arguments?.getString(
                        AppDestination.ASSESSMENT_STATE_ARGUMENT,
                    ),
                )
                val assessmentState = AssessmentChallengeStateCodec.decode(encodedState)
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    difficulty,
                    encodedState,
                    settingsViewModel.uiState.settings.gameDurationMinutes,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.ASSESSMENT_CHALLENGE,
                        aiFirstEnabled = settingsViewModel.uiState.settings.aiFirstEnabled,
                        difficulty = difficulty,
                        onCompletionCommitted = refreshCompletion,
                        timeControlMinutes =
                            settingsViewModel.uiState.settings.gameDurationMinutes,
                        sessionVariantId = encodedState,
                        assessmentState = assessmentState,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onContinueAssessment = gameViewModel::continueAssessmentChallenge,
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_BLIND_SETUP) {
                val unlocked = difficultyEntries
                    .filter { it.isPlayable }
                    .mapTo(linkedSetOf()) { it.difficulty }
                val factory = remember(gameSessionRepository, unlocked) {
                    ChineseChessBlindViewModel.factory(gameSessionRepository, unlocked)
                }
                val blindViewModel: ChineseChessBlindViewModel = viewModel(factory = factory)
                val openChallenge: (PreparedBlindChallenge) -> Unit = { prepared ->
                    navigationViewModel.recordChineseChessSelection(
                        StoredGameMode.BLIND_CHALLENGE,
                        prepared.difficulty,
                    )
                    navController.navigate(
                        AppDestination.chineseChessBlindGame(prepared.difficulty),
                    )
                }
                ChineseChessBlindChallengeScreen(
                    state = blindViewModel.uiState,
                    onBack = navController::popBackStack,
                    onDifficultySelected = blindViewModel::selectDifficulty,
                    onStart = {
                        blindViewModel.prepareNewChallenge()?.let(openChallenge)
                    },
                    onContinueSaved = {
                        blindViewModel.continueSavedChallenge()?.let(openChallenge)
                    },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_BLIND_GAME,
                arguments = listOf(
                    navArgument(AppDestination.BLIND_DIFFICULTY_ARGUMENT) {
                        type = NavType.IntType
                    },
                ),
            ) { backStackEntry ->
                val difficultyCode = backStackEntry.arguments
                    ?.getInt(AppDestination.BLIND_DIFFICULTY_ARGUMENT)
                val difficulty = checkNotNull(
                    Difficulty.entries.firstOrNull { it.code == difficultyCode },
                ) { "Unsupported blind-challenge difficulty" }
                check(
                    difficultyEntries.any {
                        it.difficulty == difficulty && it.isPlayable
                    },
                ) { "Blind-challenge difficulty is locked" }
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    difficulty,
                    settingsViewModel.uiState.settings.gameDurationMinutes,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.BLIND_CHALLENGE,
                        aiFirstEnabled = settingsViewModel.uiState.settings.aiFirstEnabled,
                        difficulty = difficulty,
                        onCompletionCommitted = refreshCompletion,
                        timeControlMinutes =
                            settingsViewModel.uiState.settings.gameDurationMinutes,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_STREAK_SETUP) {
                val unlocked = difficultyEntries
                    .filter { it.isPlayable }
                    .mapTo(linkedSetOf()) { it.difficulty }
                val factory = remember(gameSessionRepository, unlocked) {
                    ChineseChessStreakViewModel.factory(
                        repository = gameSessionRepository,
                        unlockedDifficulties = unlocked,
                    )
                }
                val streakViewModel: ChineseChessStreakViewModel =
                    viewModel(factory = factory)
                val openChallenge: (PreparedStreakChallenge) -> Unit = { prepared ->
                    navigationViewModel.recordChineseChessSelection(
                        StoredGameMode.STREAK_CHALLENGE,
                        prepared.difficulty,
                    )
                    navController.navigate(
                        AppDestination.chineseChessStreakGame(
                            prepared.difficulty,
                            prepared.state,
                        ),
                    )
                }
                ChineseChessStreakChallengeScreen(
                    state = streakViewModel.uiState,
                    onBack = navController::popBackStack,
                    onDifficultySelected = streakViewModel::selectStartingDifficulty,
                    onStart = {
                        streakViewModel.prepareNewChallenge()?.let(openChallenge)
                    },
                    onContinueSaved = {
                        streakViewModel.continueSavedChallenge()?.let(openChallenge)
                    },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_STREAK_GAME,
                arguments = listOf(
                    navArgument(AppDestination.STREAK_DIFFICULTY_ARGUMENT) {
                        type = NavType.IntType
                    },
                    navArgument(AppDestination.STREAK_STATE_ARGUMENT) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val difficultyCode = backStackEntry.arguments
                    ?.getInt(AppDestination.STREAK_DIFFICULTY_ARGUMENT)
                val difficulty = checkNotNull(
                    Difficulty.entries.firstOrNull { it.code == difficultyCode },
                ) { "Unsupported streak-challenge difficulty" }
                val encodedState = checkNotNull(
                    backStackEntry.arguments?.getString(
                        AppDestination.STREAK_STATE_ARGUMENT,
                    ),
                )
                val streakState = StreakChallengeStateCodec.decode(encodedState)
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    difficulty,
                    encodedState,
                    settingsViewModel.uiState.settings.gameDurationMinutes,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.STREAK_CHALLENGE,
                        aiFirstEnabled = settingsViewModel.uiState.settings.aiFirstEnabled,
                        difficulty = difficulty,
                        onCompletionCommitted = refreshCompletion,
                        timeControlMinutes =
                            settingsViewModel.uiState.settings.gameDurationMinutes,
                        sessionVariantId = encodedState,
                        streakState = streakState,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onContinueStreak = gameViewModel::continueStreakChallenge,
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_TIMED_SETUP) {
                val unlocked = difficultyEntries
                    .filter { it.isPlayable }
                    .mapTo(linkedSetOf()) { it.difficulty }
                val factory = remember(gameSessionRepository, unlocked) {
                    ChineseChessTimedChallengeViewModel.factory(
                        repository = gameSessionRepository,
                        unlockedDifficulties = unlocked,
                    )
                }
                val timedViewModel: ChineseChessTimedChallengeViewModel =
                    viewModel(factory = factory)
                val openChallenge: (PreparedTimedChallenge) -> Unit = { prepared ->
                    navigationViewModel.recordChineseChessSelection(
                        StoredGameMode.TIMED_CHALLENGE,
                        prepared.difficulty,
                    )
                    navController.navigate(
                        AppDestination.chineseChessTimedGame(
                            prepared.difficulty,
                            prepared.secondsPerMove,
                        ),
                    )
                }
                ChineseChessTimedChallengeScreen(
                    state = timedViewModel.uiState,
                    onBack = navController::popBackStack,
                    onDifficultySelected = timedViewModel::selectDifficulty,
                    onSecondsSelected = timedViewModel::selectSecondsPerMove,
                    onStart = {
                        timedViewModel.prepareNewChallenge()?.let(openChallenge)
                    },
                    onContinueSaved = {
                        timedViewModel.continueSavedChallenge()?.let(openChallenge)
                    },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_TIMED_GAME,
                arguments = listOf(
                    navArgument(AppDestination.TIMED_DIFFICULTY_ARGUMENT) {
                        type = NavType.IntType
                    },
                    navArgument(AppDestination.TIMED_SECONDS_ARGUMENT) {
                        type = NavType.IntType
                    },
                ),
            ) { backStackEntry ->
                val difficultyCode = backStackEntry.arguments
                    ?.getInt(AppDestination.TIMED_DIFFICULTY_ARGUMENT)
                val difficulty = checkNotNull(
                    Difficulty.entries.firstOrNull { it.code == difficultyCode },
                ) { "Unsupported timed-challenge difficulty" }
                check(
                    difficultyEntries.any {
                        it.difficulty == difficulty && it.isPlayable
                    },
                ) { "Timed-challenge difficulty is locked" }
                val secondsPerMove = backStackEntry.arguments
                    ?.getInt(AppDestination.TIMED_SECONDS_ARGUMENT)
                    ?: error("Timed challenge clock is missing")
                val sessionVariant =
                    TimedChallengeConfig.sessionVariant(secondsPerMove)
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    difficulty,
                    secondsPerMove,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.TIMED_CHALLENGE,
                        aiFirstEnabled = settingsViewModel.uiState.settings.aiFirstEnabled,
                        difficulty = difficulty,
                        onCompletionCommitted = refreshCompletion,
                        perMoveTimeLimitSeconds = secondsPerMove,
                        sessionVariantId = sessionVariant,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_CUSTOM_SETUP) {
                val unlocked = difficultyEntries
                    .filter { it.isPlayable }
                    .mapTo(linkedSetOf()) { it.difficulty }
                val factory = remember(gameSessionRepository, unlocked) {
                    ChineseChessSetupViewModel.factory(
                        repository = gameSessionRepository,
                        unlockedDifficulties = unlocked,
                    )
                }
                val setupViewModel: ChineseChessSetupViewModel = viewModel(factory = factory)
                val openPreparedPosition: (PreparedCustomPosition) -> Unit =
                    { prepared ->
                        navigationViewModel.recordChineseChessSelection(
                            StoredGameMode.CUSTOM_POSITION,
                            prepared.difficulty,
                        )
                        navController.navigate(
                            AppDestination.chineseChessCustomGame(
                                prepared.difficulty,
                                prepared.engineState,
                            ),
                        )
                    }
                ChineseChessSetupScreen(
                    state = setupViewModel.uiState,
                    onBack = navController::popBackStack,
                    onSquareTap = setupViewModel::onSquareTap,
                    onSideSelected = setupViewModel::selectSide,
                    onPieceSelected = setupViewModel::selectPieceType,
                    onSideToMoveSelected = setupViewModel::selectSideToMove,
                    onDifficultySelected = setupViewModel::selectDifficulty,
                    onClear = setupViewModel::clearBoard,
                    onResetStandard = setupViewModel::resetStandardPosition,
                    onStart = {
                        setupViewModel.prepareNewGame()?.let(openPreparedPosition)
                    },
                    onContinueSaved = {
                        setupViewModel.continueSavedGame()?.let(openPreparedPosition)
                    },
                    onImportFen = setupViewModel::importFen,
                    onExportFen = setupViewModel::exportFen,
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_CUSTOM_GAME,
                arguments = listOf(
                    navArgument(AppDestination.CUSTOM_DIFFICULTY_ARGUMENT) {
                        type = NavType.IntType
                    },
                    navArgument(AppDestination.CUSTOM_POSITION_ARGUMENT) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val difficultyCode = backStackEntry.arguments
                    ?.getInt(AppDestination.CUSTOM_DIFFICULTY_ARGUMENT)
                val difficulty = checkNotNull(
                    Difficulty.entries.firstOrNull { it.code == difficultyCode },
                ) { "Unsupported custom-position difficulty" }
                check(
                    difficultyEntries.any {
                        it.difficulty == difficulty && it.isPlayable
                    },
                ) { "Custom-position difficulty is locked" }
                val encodedPosition = CustomPositionStateCodec.decode(
                    checkNotNull(
                        backStackEntry.arguments?.getString(
                            AppDestination.CUSTOM_POSITION_ARGUMENT,
                        ),
                    ),
                )
                val sessionVariant = CustomPositionStateCodec.sessionVariant(encodedPosition)
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    difficulty,
                    sessionVariant,
                    settingsViewModel.uiState.settings.gameDurationMinutes,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.CUSTOM_POSITION,
                        difficulty = difficulty,
                        initialPositionState = encodedPosition,
                        sessionVariantId = sessionVariant,
                        onCompletionCommitted = refreshCompletion,
                        timeControlMinutes =
                            settingsViewModel.uiState.settings.gameDurationMinutes,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_DIFFICULTY) {
                ChineseChessDifficultyScreen(
                    onBack = navController::popBackStack,
                    tutorialCompleted = tutorialViewModel.uiState.progress.isCompleted,
                    winsByDifficulty =
                        chineseChessWins,
                    onDifficultySelected = { difficulty ->
                        if (
                            difficultyEntries.any {
                                it.difficulty == difficulty && it.isPlayable
                            }
                        ) {
                            navigationViewModel.recordChineseChessSelection(
                                StoredGameMode.HUMAN_VS_AI,
                                difficulty,
                            )
                            navController.navigate(
                                AppDestination.chineseChessAiGame(difficulty),
                            )
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_AUTO_PLAY_DIFFICULTY) {
                ChineseChessDifficultyScreen(
                    onBack = navController::popBackStack,
                    tutorialCompleted = tutorialViewModel.uiState.progress.isCompleted,
                    winsByDifficulty = chineseChessWins,
                    onDifficultySelected = { difficulty ->
                        if (
                            difficultyEntries.any {
                                it.difficulty == difficulty && it.isPlayable
                            }
                        ) {
                            navigationViewModel.recordChineseChessSelection(
                                StoredGameMode.AI_AUTO_PLAY,
                                difficulty,
                            )
                            navController.navigate(
                                AppDestination.chineseChessAutoPlayGame(difficulty),
                            )
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_TUTORIAL) {
                val practice = availableTutorialEndgame(
                    tutorialViewModel.uiState, endgameViewModel.uiState,
                )
                ChineseChessTutorialScreen(
                    state = tutorialViewModel.uiState,
                    onBack = navController::popBackStack,
                    onContinueReading = tutorialViewModel::advanceReadingStep,
                    onPracticeSquareTap = tutorialViewModel::onPracticeSquareTap,
                    onCompletePractice = tutorialViewModel::completePractice,
                    onAnswerQuiz = tutorialViewModel::answerQuiz,
                    onCompleteQuiz = tutorialViewModel::completeQuiz,
                    practiceTitle = practice?.title,
                    onOpenEndgamePractice = {
                        // Recheck at activation; an optimistic COMPLETE state is
                        // not a saved checkpoint while isSaving is still true.
                        availableTutorialEndgame(
                            tutorialViewModel.uiState, endgameViewModel.uiState,
                        )?.let { level ->
                            navController.navigate(AppDestination.chineseChessEndgame(level.id)) {
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_ENDGAMES) {
                ChineseChessEndgameScreen(
                    state = endgameViewModel.uiState,
                    onBack = navController::popBackStack,
                    onModeSelected = endgameViewModel::selectMode,
                    onDifficultySelected = endgameViewModel::selectDifficulty,
                    onThemeSelected = endgameViewModel::selectTheme,
                    onRandomChallenge = endgameViewModel::randomChallenge,
                    onLevelSelected = { levelId ->
                        val entry = endgameViewModel.uiState.entries.firstOrNull {
                            it.level.id == levelId
                        }
                        if (entry?.isUnlocked == true) {
                            navController.navigate(AppDestination.chineseChessEndgame(levelId))
                        }
                    },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_ENDGAME_GAME,
                arguments = listOf(
                    navArgument(AppDestination.ENDGAME_LEVEL_ARGUMENT) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val levelId = checkNotNull(
                    backStackEntry.arguments?.getString(
                        AppDestination.ENDGAME_LEVEL_ARGUMENT,
                    ),
                )
                val level = checkNotNull(endgameViewModel.level(levelId)) {
                    "Unknown Chinese chess endgame route"
                }
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    endgameViewModel,
                    level,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.ENDGAME,
                        difficulty = level.difficulty,
                        initialPositionState = level.initialEngineState,
                        sessionVariantId = endgamePack.sessionVariantId(level.id),
                        endgameTitle = level.title,
                        endgameMaxPlayerMoves = level.maxPlayerMoves,
                        onCompletionCommitted = refreshCompletion,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(AppDestination.CHINESE_CHESS_GAME) {
                val timeControlMinutes =
                    settingsViewModel.uiState.settings.gameDurationMinutes
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    timeControlMinutes,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        timeControlMinutes = timeControlMinutes,
                        onCompletionCommitted = refreshCompletion,
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_AI_GAME,
                arguments = listOf(
                    navArgument(AppDestination.AI_DIFFICULTY_ARGUMENT) {
                        type = NavType.IntType
                    },
                ),
            ) { backStackEntry ->
                val difficultyCode = backStackEntry.arguments
                    ?.getInt(AppDestination.AI_DIFFICULTY_ARGUMENT)
                val difficulty = checkNotNull(
                    Difficulty.entries.firstOrNull {
                        it.code == difficultyCode
                    },
                ) {
                    "Unsupported Chinese chess AI route"
                }
                val factory = remember(
                    gameSessionRepository,
                    statisticsViewModel,
                    gameRecordsViewModel,
                    difficulty,
                    settingsViewModel.uiState.settings.gameDurationMinutes,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.HUMAN_VS_AI,
                        aiFirstEnabled = settingsViewModel.uiState.settings.aiFirstEnabled,
                        difficulty = difficulty,
                        onCompletionCommitted = refreshCompletion,
                        timeControlMinutes =
                            settingsViewModel.uiState.settings.gameDurationMinutes,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_AUTO_PLAY_GAME,
                arguments = listOf(
                    navArgument(AppDestination.AI_DIFFICULTY_ARGUMENT) {
                        type = NavType.IntType
                    },
                ),
            ) { backStackEntry ->
                val difficultyCode = backStackEntry.arguments
                    ?.getInt(AppDestination.AI_DIFFICULTY_ARGUMENT)
                val difficulty = checkNotNull(
                    Difficulty.entries.firstOrNull { it.code == difficultyCode },
                ) {
                    "Unsupported Chinese chess auto-play route"
                }
                val settings = settingsViewModel.uiState.settings
                val factory = remember(
                    gameSessionRepository,
                    gameRecordsViewModel,
                    difficulty,
                    settings.gameDurationMinutes,
                    settings.autoContinueEnabled,
                    settings.autoContinueGameLimit,
                    pikafishNetworkProvider,
                ) {
                    ChineseChessGameViewModel.factory(
                        repository = gameSessionRepository,
                        mode = StoredGameMode.AI_AUTO_PLAY,
                        difficulty = difficulty,
                        onCompletionCommitted = refreshCompletion,
                        timeControlMinutes = settings.gameDurationMinutes,
                        autoContinueEnabled = settings.autoContinueEnabled,
                        autoContinueGameLimit = settings.autoContinueGameLimit,
                        engineFactory = {
                            NativeChineseChessEngine(
                                pikafishNetworkProvider::requireNetworkPath,
                            )
                        },
                    )
                }
                val gameViewModel: ChineseChessGameViewModel = viewModel(factory = factory)
                ChineseChessGameSoundEffect(
                    gameViewModel,
                    settingsViewModel.uiState.settings.soundEnabled,
                )
                ChineseChessGameScreen(
                    state = gameViewModel.uiState,
                    onRetrySave = gameViewModel::retryTerminalSave,
                    onSquareTap = gameViewModel::onSquareTap,
                    onUndo = gameViewModel::undo,
                    onHint = gameViewModel::requestHint,
                    onResign = gameViewModel::resign,
                    onDraw = gameViewModel::offerOrAcceptDraw,
                    onNaturalLimitClaim = gameViewModel::claimNaturalLimit,
                    onToggleAutoPlay = gameViewModel::toggleAutoPlayPaused,
                    onAutoPlaySpeedChange = gameViewModel::setAutoPlaySpeed,
                    onAutoPlaySpeedChangeFinished =
                        gameViewModel::persistAutoPlaySpeed,
                    onRestart = {
                        gameViewModel.restartWithAiFirst(settingsViewModel.uiState.settings.aiFirstEnabled)
                    },
                    onBack = navController::popBackStack,
                    onSettings = {
                        navController.navigate(AppDestination.SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(AppDestination.GAME_RECORDS) {
                LaunchedEffect(database) { gameRecordsViewModel.reload() }
                GameRecordsScreen(
                    state = gameRecordsViewModel.uiState,
                    onBack = navController::popBackStack,
                    onCategorySelected = gameRecordsViewModel::selectCategory,
                    onToggleFavorite = gameRecordsViewModel::toggleFavorite,
                    onGameTypeSelected = gameRecordsViewModel::selectGameType,
                    onOpenRecord = { recordId ->
                        when (gameRecordsViewModel.uiState.records.firstOrNull { it.recordId == recordId }?.gameType) {
                            GameType.GO -> navController.navigate(AppDestination.goRecord(recordId))
                            GameType.LANZHOU_SQUARE_CHESS -> navController.navigate(AppDestination.fangqiRecord(recordId))
                            GameType.TIGER_AND_GOAT -> navController.navigate(AppDestination.tigerGoatRecord(recordId))
                            GameType.CHINESE_CHESS -> navController.navigate(AppDestination.chineseChessRecord(recordId))
                            else -> Unit
                        }
                    },
                )
            }
            composable(AppDestination.FANGQI_RECORD, arguments = listOf(navArgument(AppDestination.GAME_RECORD_ID_ARGUMENT) {
                type = NavType.StringType
            })) { entry ->
                val recordId = checkNotNull(entry.arguments?.getString(AppDestination.GAME_RECORD_ID_ARGUMENT))
                FangqiStoredRecordRoute(recordId, database, navController::popBackStack)
            }
            composable(AppDestination.TIGER_GOAT_RECORD, arguments = listOf(navArgument(AppDestination.GAME_RECORD_ID_ARGUMENT) {
                type = NavType.StringType
            })) { entry ->
                val recordId = checkNotNull(entry.arguments?.getString(AppDestination.GAME_RECORD_ID_ARGUMENT))
                TigerGoatStoredRecordRoute(recordId, database, navController::popBackStack)
            }
            composable(AppDestination.GO_RECORD, arguments = listOf(navArgument(AppDestination.GAME_RECORD_ID_ARGUMENT) {
                type = NavType.StringType
            })) { entry ->
                val recordId = checkNotNull(entry.arguments?.getString(AppDestination.GAME_RECORD_ID_ARGUMENT))
                GoStoredRecordRoute(recordId, database, goStorage.gate, navController::popBackStack,
                    soundEnabled = settingsViewModel.uiState.settings.soundEnabled)
            }
            composable(AppDestination.PROFILE) {
                ProfileScreen(
                    summary = growthSummary,
                    selectedAppearanceCode =
                        settingsViewModel.uiState.settings.selectedAppearanceCode,
                    onSelectAppearance = { appearance ->
                        if (appearance in growthSummary.unlockedAppearances) {
                            settingsViewModel.setSelectedAppearance(appearance.code)
                        }
                    },
                    onBack = navController::popBackStack,
                )
            }
            composable(
                route = AppDestination.CHINESE_CHESS_RECORD,
                arguments = listOf(
                    navArgument(AppDestination.GAME_RECORD_ID_ARGUMENT) {
                        type = NavType.StringType
                    },
                ),
            ) { backStackEntry ->
                val recordId = checkNotNull(
                    backStackEntry.arguments?.getString(AppDestination.GAME_RECORD_ID_ARGUMENT),
                )
                val factory = remember(recordId, gameRecordRepository) {
                    ChineseChessReplayViewModel.factory(
                        recordId = recordId,
                        repository = gameRecordRepository,
                        engineFactory = { NativeChineseChessEngine() },
                    )
                }
                val replayViewModel: ChineseChessReplayViewModel = viewModel(factory = factory)
                ChineseChessReplayScreen(
                    state = replayViewModel.uiState,
                    onBack = navController::popBackStack,
                    onPrevious = replayViewModel::previous,
                    onNext = replayViewModel::next,
                    onJumpToStart = replayViewModel::jumpToStart,
                    onJumpToEnd = replayViewModel::jumpToEnd,
                    onTogglePlayback = replayViewModel::togglePlayback,
                    onSpeedChange = replayViewModel::setSpeed,
                )
            }
            composable(AppDestination.SETTINGS) {
                SettingsScreen(
                    state = settingsViewModel.uiState,
                    onBack = navController::popBackStack,
                    onDefaultDifficulty = settingsViewModel::setDefaultDifficulty,
                    onAutoContinue = settingsViewModel::setAutoContinue,
                    onAdjustAutoContinueLimit =
                        settingsViewModel::adjustAutoContinueLimit,
                    onSoundEnabled = settingsViewModel::setSoundEnabled,
                    onAiFirstEnabled = settingsViewModel::setAiFirstEnabled,
                    onHandicap = {
                        // Dispose any underlying timed/AI game before starting another mode.
                        // Its database checkpoint remains intact until a new game is opened.
                        navController.navigate(AppDestination.CHINESE_CHESS_HANDICAP_SETUP) {
                            popUpTo(AppDestination.HOME)
                        }
                    },
                    onHighlightCondition = settingsViewModel::setHighlightCondition,
                    onTimeLimitEnabled = settingsViewModel::setTimeLimitEnabled,
                    onAdjustDuration = settingsViewModel::adjustDuration,
                    backupState = backupViewModel.uiState,
                    onExportData = {
                        createBackupDocument.launch(BACKUP_FILE_NAME)
                    },
                    onRestoreData = {
                        openBackupDocument.launch(
                            arrayOf("application/octet-stream", "text/plain"),
                        )
                    },
                    onOpenSourceLicenses = {
                        navController.navigate(AppDestination.OPEN_SOURCE_LICENSES) {
                            launchSingleTop = true
                        }
                    },
                )
                val restoreUri = pendingRestoreUri
                if (restoreUri != null) {
                    AlertDialog(
                        onDismissRequest = { pendingRestoreUri = null },
                        title = {
                            Text(stringResource(R.string.data_backup_restore_confirm_title))
                        },
                        text = {
                            Text(stringResource(R.string.data_backup_restore_confirm_body))
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    pendingRestoreUri = null
                                    backupViewModel.restore(
                                        openInputStream = {
                                            context.contentResolver.openInputStream(restoreUri)
                                        },
                                        beforeRestore = stopDataWriters,
                                        // Activity.recreate retains these VMs; explicitly reload each data owner.
                                        onFinished = reloadDataOwners,
                                        onRestored = {},
                                    )
                                },
                            ) {
                                Text(
                                    stringResource(
                                        R.string.data_backup_restore_confirm_action,
                                    ),
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { pendingRestoreUri = null }) {
                                Text(stringResource(R.string.data_backup_restore_cancel))
                            }
                        },
                    )
                }
            }
            composable(AppDestination.OPEN_SOURCE_LICENSES) {
                OpenSourceLicensesScreen(onBack = navController::popBackStack)
            }
        }
    }
}

private fun isValidChineseChessState(bytes: ByteArray): Boolean =
    try {
        NativeChineseChessEngine().use { engine ->
            engine.restore(bytes) == RestoreResult.Restored
        }
    } catch (_: RuntimeException) {
        false
    } catch (_: LinkageError) {
        false
    }

private const val BACKUP_FILE_NAME = "MasterofChessStrategy-backup.mocs"

@Composable
private fun ChineseChessGameSoundEffect(
    viewModel: ChineseChessGameViewModel,
    soundEnabled: Boolean,
) {
    ChineseChessRuntimeEffect(viewModel)
    ChineseChessSoundEffect(viewModel.soundEvents, soundEnabled)
}

@Composable
internal fun ChineseChessGameScreen(
    state: ChineseChessGameUiState,
    onSquareTap: (BoardPosition) -> Unit,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onResign: () -> Unit,
    onRestart: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onDraw: () -> Unit = {},
    onNaturalLimitClaim: () -> Unit = {},
    onToggleAutoPlay: () -> Unit = {},
    onAutoPlaySpeedChange: (Float) -> Unit = {},
    onAutoPlaySpeedChangeFinished: () -> Unit = {},
    onSettings: () -> Unit = {},
    onContinueStreak: () -> Unit = {},
    onContinueAssessment: () -> Unit = {},
    onRetrySave: () -> Unit = {},
) {
    BackHandler(
        enabled =
            state.isRestoring ||
                state.hasUncommittedResult ||
                state.isPersisting ||
                state.isAiThinking ||
                state.isHintThinking,
    ) {
        // Leave only after engine and persistence work reaches a safe checkpoint.
    }
    MocsTheme {
        Surface(modifier = modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GameHeader(state, onBack, onSettings)
                HorizontalDivider()
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    if (maxWidth >= 720.dp) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            BoardPanel(
                                state = state,
                                onSquareTap = onSquareTap,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
                            )
                            GameControls(
                                state = state,
                                onUndo = onUndo,
                                onHint = onHint,
                                onResign = onResign,
                                onDraw = onDraw,
                                onNaturalLimitClaim = onNaturalLimitClaim,
                                onToggleAutoPlay = onToggleAutoPlay,
                                onAutoPlaySpeedChange = onAutoPlaySpeedChange,
                                onAutoPlaySpeedChangeFinished =
                                    onAutoPlaySpeedChangeFinished,
                                onRestart = onRestart,
                                onRetrySave = onRetrySave,
                                onContinueStreak = onContinueStreak,
                                onContinueAssessment = onContinueAssessment,
                                modifier = Modifier
                                    .widthIn(min = 240.dp, max = 320.dp)
                                    .fillMaxHeight(),
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            BoardPanel(
                                state = state,
                                onSquareTap = onSquareTap,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                            )
                            GameControls(
                                state = state,
                                onUndo = onUndo,
                                onHint = onHint,
                                onResign = onResign,
                                onDraw = onDraw,
                                onNaturalLimitClaim = onNaturalLimitClaim,
                                onToggleAutoPlay = onToggleAutoPlay,
                                onAutoPlaySpeedChange = onAutoPlaySpeedChange,
                                onAutoPlaySpeedChangeFinished =
                                    onAutoPlaySpeedChangeFinished,
                                onRestart = onRestart,
                                onRetrySave = onRetrySave,
                                onContinueStreak = onContinueStreak,
                                onContinueAssessment = onContinueAssessment,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameHeader(
    state: ChineseChessGameUiState,
    onBack: () -> Unit,
    onSettings: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = onBack,
                enabled =
                    !state.isRestoring &&
                        !state.isPersisting &&
                        !state.hasUncommittedResult &&
                        !state.isAiThinking &&
                        !state.isHintThinking,
                modifier = Modifier.testTag(GAME_BACK_BUTTON_TAG),
            ) {
                Text(stringResource(R.string.back))
            }
            Column {
                Text(
                    text = stringResource(R.string.chinese_chess_title),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = gameModeTitle(state),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (state.isAiGame && !state.isAutoPlay) {
                    Text(
                        text = stringResource(
                            if (state.playerSide == ChineseChessSide.RED) R.string.player_red_side
                            else R.string.player_black_side,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = gameStatusText(state),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    text = when {
                        state.isTimedChallenge -> {
                            val side = stringResource(
                                if (state.currentSide == ChineseChessSide.RED) {
                                    R.string.red_side
                                } else {
                                    R.string.black_side
                                },
                            )
                            val remaining = if (
                                state.currentSide == ChineseChessSide.RED
                            ) {
                                state.redRemainingMillis
                            } else {
                                state.blackRemainingMillis
                            }
                            stringResource(
                                R.string.timed_challenge_active_clock,
                                side,
                                formatClock(remaining),
                            )
                        }
                        state.timeControlMinutes == null -> {
                            stringResource(R.string.unlimited_duration)
                        }
                        else -> {
                            val red = stringResource(
                                R.string.red_clock,
                                formatClock(state.redRemainingMillis),
                            )
                            val black = stringResource(
                                R.string.black_clock,
                                formatClock(state.blackRemainingMillis),
                            )
                            "$red · $black"
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            TextButton(
                onClick = onSettings,
                enabled =
                    !state.isRestoring &&
                        !state.isPersisting &&
                        !state.hasUncommittedResult &&
                        !state.isAiThinking &&
                        !state.isHintThinking,
                modifier = Modifier.testTag(GAME_SETTINGS_BUTTON_TAG),
            ) {
                Text(stringResource(R.string.settings_title))
            }
        }
    }
}

@Composable
private fun BoardPanel(
    state: ChineseChessGameUiState,
    onSquareTap: (BoardPosition) -> Unit,
    modifier: Modifier,
) {
    Card(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(10.dp),
            contentAlignment = Alignment.Center,
        ) {
            ChineseChessBoard(
                state = state,
                onSquareTap = onSquareTap,
            )
        }
    }
}

@Composable
private fun GameControls(
    state: ChineseChessGameUiState,
    onUndo: () -> Unit,
    onHint: () -> Unit,
    onResign: () -> Unit,
    onDraw: () -> Unit,
    onNaturalLimitClaim: () -> Unit,
    onToggleAutoPlay: () -> Unit,
    onAutoPlaySpeedChange: (Float) -> Unit,
    onAutoPlaySpeedChangeFinished: () -> Unit,
    onRestart: () -> Unit,
    onRetrySave: () -> Unit,
    onContinueStreak: () -> Unit,
    onContinueAssessment: () -> Unit,
    modifier: Modifier,
) {
    val controlAvailable =
        state.isEngineAvailable &&
            !state.isRestoring &&
            !state.isPersisting &&
            !state.hasUncommittedResult &&
            !state.isAiThinking &&
            !state.isHintThinking
    var showResignConfirmation by remember { mutableStateOf(false) }
    var showNaturalLimitConfirmation by remember { mutableStateOf(false) }
    if (showResignConfirmation) {
        AlertDialog(
            onDismissRequest = { showResignConfirmation = false },
            title = { Text(stringResource(R.string.resign_confirm_title)) },
            text = { Text(stringResource(R.string.resign_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showResignConfirmation = false
                        onResign()
                    },
                ) {
                    Text(stringResource(R.string.resign_confirm_action))
                }
            },
            dismissButton = {
                TextButton(onClick = { showResignConfirmation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    if (showNaturalLimitConfirmation) {
        AlertDialog(
            onDismissRequest = { showNaturalLimitConfirmation = false },
            title = { Text(stringResource(R.string.natural_limit_confirm_title)) },
            text = {
                Column {
                    Text(stringResource(R.string.natural_limit_confirm_message))
                    state.naturalLimitReview?.let { review ->
                        Text(stringResource(R.string.natural_limit_current_count, review.effectivePlies))
                        if (!review.completeRecord) {
                            Text(stringResource(R.string.natural_limit_incomplete_record))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showNaturalLimitConfirmation = false
                    onNaturalLimitClaim()
                }) { Text(stringResource(R.string.natural_limit_confirm_action)) }
            },
            dismissButton = {
                TextButton(onClick = { showNaturalLimitConfirmation = false }) {
                    Text(stringResource(R.string.cancel))
                }
            },
        )
    }
    Card(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.game_controls),
                style = MaterialTheme.typography.titleLarge,
            )
            state.ruleRevision?.let { revision ->
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.testTag("xiangqi_rule_revision_notice"),
                ) {
                    Text(
                        text = stringResource(
                            if (revision == ChineseChessRuleRevision.LEGACY_COMPATIBILITY)
                                R.string.xiangqi_rule_revision_legacy_title
                            else R.string.xiangqi_rule_revision_current_title,
                        ),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(
                            if (revision == ChineseChessRuleRevision.LEGACY_COMPATIBILITY)
                                R.string.xiangqi_rule_revision_legacy_description
                            else R.string.xiangqi_rule_revision_current_description,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Text(
                text = selectionText(state),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (state.hasUncommittedResult) {
                Text(stringResource(R.string.terminal_save_pending))
                Button(onClick = onRetrySave, enabled = !state.isPersisting,
                    modifier = Modifier.fillMaxWidth().testTag("retry_terminal_save")) {
                    Text(stringResource(R.string.retry_terminal_save))
                }
            }
            if (state.isEndgame) {
                Text(
                    text = stringResource(
                        R.string.endgame_move_goal,
                        requireNotNull(state.endgameMaxPlayerMoves),
                        state.endgamePlayerMovesUsed,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            if (state.isStreakChallenge) {
                Text(
                    text = stringResource(
                        R.string.streak_challenge_progress,
                        state.currentStreak,
                        state.bestStreak,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
                state.streakNextDifficulty?.let { next ->
                    Text(
                        text = stringResource(
                            R.string.streak_challenge_next_difficulty,
                            difficultyTitle(next),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            if (state.isAssessmentChallenge) {
                Text(
                    text = stringResource(
                        R.string.assessment_challenge_progress,
                        state.assessmentCompletedGames +
                            if (state.result == GameResult.ONGOING) 1 else 0,
                        state.assessmentRating,
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(
                        R.string.assessment_challenge_record,
                        state.assessmentWins,
                        state.assessmentDraws,
                        state.assessmentLosses,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                state.assessmentNextDifficulty?.let { next ->
                    Text(
                        text = stringResource(
                            R.string.assessment_challenge_next_difficulty,
                            difficultyTitle(next),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            state.feedback?.let { feedback ->
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    Text(
                        text = feedbackText(feedback),
                        modifier = Modifier.padding(12.dp),
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onUndo,
                    enabled = state.isInteractionEnabled && state.canUndo,
                    modifier = Modifier
                        .weight(1f)
                        .testTag(UNDO_BUTTON_TAG),
                ) {
                    Text(undoButtonText(state))
                }
                if (state.isStreakChallenge) {
                    Button(
                        onClick = onContinueStreak,
                        enabled =
                            controlAvailable &&
                                state.result != GameResult.ONGOING &&
                                state.streakNextDifficulty != null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(STREAK_NEXT_GAME_TAG),
                    ) {
                        Text(
                            stringResource(
                                if (state.result == GameResult.ONGOING) {
                                    R.string.streak_challenge_in_progress
                                } else {
                                    R.string.streak_challenge_next_game
                                },
                            ),
                        )
                    }
                } else if (state.isAssessmentChallenge) {
                    Button(
                        onClick = onContinueAssessment,
                        enabled =
                            controlAvailable &&
                                state.result != GameResult.ONGOING &&
                                state.assessmentNextDifficulty != null &&
                                !state.assessmentFinished,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(ASSESSMENT_NEXT_GAME_TAG),
                    ) {
                        Text(
                            stringResource(
                                when {
                                    state.assessmentFinished ->
                                        R.string.assessment_challenge_finished
                                    state.result == GameResult.ONGOING ->
                                        R.string.assessment_challenge_in_progress
                                    else -> R.string.assessment_challenge_next_game
                                },
                            ),
                        )
                    }
                } else {
                    OutlinedButton(
                        onClick = onRestart,
                        enabled = controlAvailable,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(RESTART_BUTTON_TAG),
                    ) {
                        Text(stringResource(R.string.restart))
                    }
                }
            }

            if (state.isAutoPlay) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onToggleAutoPlay,
                        enabled =
                            state.isEngineAvailable &&
                                !state.isRestoring &&
                                !state.isPersisting && !state.hasUncommittedResult,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(AUTO_PLAY_TOGGLE_TAG),
                    ) {
                        Text(
                            stringResource(
                                if (state.isAutoPlayPaused) {
                                    R.string.resume_auto_play
                                } else {
                                    R.string.pause_auto_play
                                },
                            ),
                        )
                    }
                }
                Text(stringResource(R.string.auto_play_speed, state.autoPlaySpeed))
                Slider(
                    value = state.autoPlaySpeed,
                    onValueChange = onAutoPlaySpeedChange,
                    onValueChangeFinished = onAutoPlaySpeedChangeFinished,
                    valueRange = 0.5f..4f,
                    enabled =
                        state.isEngineAvailable &&
                            !state.isRestoring &&
                            !state.isPersisting && !state.hasUncommittedResult,
                    modifier = Modifier.testTag(AUTO_PLAY_SPEED_TAG),
                )
                Text(
                    text = stringResource(
                        R.string.auto_play_progress,
                        state.completedAutoGames,
                        state.autoContinueGameLimit,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedButton(
                        onClick = onHint,
                        enabled =
                            state.isInteractionEnabled &&
                                state.result == GameResult.ONGOING &&
                                state.canRequestHint,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(HINT_BUTTON_TAG),
                    ) {
                        Text(hintButtonText(state))
                    }
                    OutlinedButton(
                        onClick = onDraw,
                        enabled =
                            state.isInteractionEnabled &&
                                state.canOfferOrAcceptDraw,
                        modifier = Modifier
                            .weight(1f)
                            .testTag(DRAW_BUTTON_TAG),
                    ) {
                        Text(
                            stringResource(
                                if (
                                    state.pendingDrawOfferSide != null &&
                                    state.pendingDrawOfferSide != state.currentSide
                                ) {
                                    R.string.accept_draw
                                } else {
                                    R.string.offer_draw
                                },
                            ),
                        )
                    }
                }
                OutlinedButton(
                    onClick = { showNaturalLimitConfirmation = true },
                    enabled = state.isInteractionEnabled && state.canClaimNaturalLimit,
                    modifier = Modifier.fillMaxWidth().testTag(NATURAL_LIMIT_BUTTON_TAG),
                ) {
                    Text(stringResource(R.string.claim_natural_limit))
                }
                OutlinedButton(
                    onClick = { showResignConfirmation = true },
                    enabled =
                        state.isInteractionEnabled &&
                            state.result == GameResult.ONGOING,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(RESIGN_BUTTON_TAG),
                ) {
                    Text(stringResource(R.string.resign))
                }
            }

            HorizontalDivider()
            Text(
                text = stringResource(R.string.rules_scope_note),
                style = MaterialTheme.typography.bodySmall,
            )
            ChineseChessBackgroundControls()
        }
    }
}

@Composable
private fun gameStatusText(state: ChineseChessGameUiState): String =
    when {
        !state.isEngineAvailable -> stringResource(R.string.engine_unavailable)
        state.isRestoring -> stringResource(R.string.restoring_game)
        state.isAiThinking -> stringResource(R.string.ai_thinking)
        state.isHintThinking -> stringResource(R.string.calculating_hint)
        state.isPersisting -> stringResource(R.string.saving_game)
        state.result == GameResult.FIRST_PLAYER_WIN -> stringResource(R.string.red_wins)
        state.result == GameResult.SECOND_PLAYER_WIN -> stringResource(R.string.black_wins)
        state.result == GameResult.DRAW -> stringResource(R.string.draw)
        state.checkedSide == ChineseChessSide.RED -> stringResource(R.string.red_in_check)
        state.checkedSide == ChineseChessSide.BLACK -> stringResource(R.string.black_in_check)
        state.currentSide == ChineseChessSide.RED -> stringResource(R.string.red_to_move)
        else -> stringResource(R.string.black_to_move)
    }

@Composable
private fun gameModeTitle(state: ChineseChessGameUiState): String {
    if (state.isHandicap) {
        return stringResource(R.string.handicap_title) + " · " + difficultyTitle(requireNotNull(state.difficulty))
    }
    if (state.isOpeningAutoPlay) {
        return stringResource(
            R.string.opening_auto_play_mode,
        ) + " · " + difficultyTitle(requireNotNull(state.difficulty))
    }
    if (state.isAssessmentChallenge) {
        return stringResource(
            R.string.assessment_challenge_ai_game,
            difficultyTitle(requireNotNull(state.difficulty)),
        )
    }
    if (state.isBlindChess) {
        return stringResource(
            R.string.blind_challenge_ai_game,
            difficultyTitle(requireNotNull(state.difficulty)),
        )
    }
    if (state.isStreakChallenge) {
        return stringResource(
            R.string.streak_challenge_ai_game,
            difficultyTitle(requireNotNull(state.difficulty)),
        )
    }
    if (state.isTimedChallenge) {
        return stringResource(
            R.string.timed_challenge_ai_game,
            difficultyTitle(requireNotNull(state.difficulty)),
            requireNotNull(state.perMoveTimeLimitSeconds),
        )
    }
    if (state.isCustomPosition) {
        return stringResource(
            R.string.custom_position_ai_game,
            difficultyTitle(requireNotNull(state.difficulty)),
        )
    }
    if (state.isEndgame) {
        return stringResource(
            R.string.endgame_game_title,
            requireNotNull(state.endgameTitle),
        )
    }
    val title = when (state.difficulty) {
        Difficulty.EASY -> R.string.difficulty_easy
        Difficulty.MEDIUM -> R.string.difficulty_medium
        Difficulty.HARD -> R.string.difficulty_hard
        Difficulty.MASTER -> R.string.difficulty_master
        null -> return stringResource(R.string.local_two_player)
    }
    return if (state.isAutoPlay) {
        stringResource(R.string.auto_play_game, stringResource(title))
    } else {
        stringResource(
            when (requireNotNull(state.difficulty)) {
                Difficulty.EASY -> R.string.easy_ai_game
                Difficulty.MEDIUM -> R.string.medium_ai_game
                Difficulty.HARD -> R.string.hard_ai_game
                Difficulty.MASTER -> R.string.master_ai_game
            },
        )
    }
}

@Composable
private fun difficultyTitle(difficulty: Difficulty): String =
    stringResource(
        when (difficulty) {
            Difficulty.EASY -> R.string.difficulty_easy
            Difficulty.MEDIUM -> R.string.difficulty_medium
            Difficulty.HARD -> R.string.difficulty_hard
            Difficulty.MASTER -> R.string.difficulty_master
        },
    )

private fun formatClock(millis: Long?): String {
    if (millis == null) return "--:--"
    val seconds = (millis.coerceAtLeast(0L) + 999L) / 1_000L
    return "%02d:%02d".format(seconds / 60L, seconds % 60L)
}

@Composable
private fun selectionText(state: ChineseChessGameUiState): String =
    if (state.result != GameResult.ONGOING) {
        stringResource(R.string.feedback_game_finished)
    } else if (state.isAutoPlayPaused) {
        stringResource(R.string.auto_play_paused_status)
    } else if (state.isAutoPlay) {
        stringResource(R.string.auto_play_watching)
    } else if (state.isHintThinking) {
        stringResource(R.string.calculating_hint)
    } else if (state.isAiThinking) {
        stringResource(R.string.wait_for_ai)
    } else {
        state.selectedPosition?.let {
        stringResource(
            R.string.selected_position,
            it.x,
            it.y,
            state.legalDestinations.size,
        )
        } ?: stringResource(R.string.select_piece_instruction)
    }

@Composable
private fun feedbackText(feedback: ChineseChessFeedback): String =
    stringResource(
        when (feedback) {
            ChineseChessFeedback.SELECT_OWN_PIECE -> R.string.feedback_select_own
            ChineseChessFeedback.WRONG_SIDE -> R.string.feedback_wrong_side
            ChineseChessFeedback.ILLEGAL_MOVE -> R.string.feedback_illegal_move
            ChineseChessFeedback.MOVE_REJECTED -> R.string.feedback_move_rejected
            ChineseChessFeedback.NOTHING_TO_UNDO -> R.string.feedback_nothing_to_undo
            ChineseChessFeedback.MOVE_UNDONE -> R.string.feedback_move_undone
            ChineseChessFeedback.GAME_RESTARTED -> R.string.feedback_game_restarted
            ChineseChessFeedback.GAME_FINISHED -> R.string.feedback_game_finished
            ChineseChessFeedback.ENGINE_UNAVAILABLE -> R.string.engine_unavailable
            ChineseChessFeedback.GAME_RESTORED -> R.string.feedback_game_restored
            ChineseChessFeedback.RESTORE_REJECTED -> R.string.feedback_restore_rejected
            ChineseChessFeedback.SAVE_FAILED -> R.string.feedback_save_failed
            ChineseChessFeedback.AI_MOVED -> R.string.feedback_ai_moved
            ChineseChessFeedback.AI_MOVE_FAILED -> R.string.feedback_ai_move_failed
            ChineseChessFeedback.UNDO_LIMIT_REACHED -> R.string.feedback_undo_limit
            ChineseChessFeedback.HINT_READY -> R.string.feedback_hint_ready
            ChineseChessFeedback.HINT_LIMIT_REACHED -> R.string.feedback_hint_limit
            ChineseChessFeedback.HINT_UNAVAILABLE -> R.string.feedback_hint_unavailable
            ChineseChessFeedback.PLAYER_RESIGNED -> R.string.feedback_player_resigned
            ChineseChessFeedback.DRAW_OFFERED -> R.string.feedback_draw_offered
            ChineseChessFeedback.DRAW_WAITING -> R.string.feedback_draw_waiting
            ChineseChessFeedback.DRAW_ACCEPTED -> R.string.feedback_draw_accepted
            ChineseChessFeedback.DRAW_DECLINED -> R.string.feedback_draw_declined
            ChineseChessFeedback.NATURAL_LIMIT_DRAW -> R.string.feedback_natural_limit_draw
            ChineseChessFeedback.NATURAL_LIMIT_FALSE_CLAIM -> R.string.feedback_natural_limit_false_claim
            ChineseChessFeedback.NATURAL_LIMIT_SECOND_FALSE_CLAIM -> R.string.feedback_natural_limit_second_false_claim
            ChineseChessFeedback.NATURAL_LIMIT_UNAVAILABLE -> R.string.feedback_natural_limit_unavailable
            ChineseChessFeedback.TIME_EXPIRED -> R.string.feedback_time_expired
            ChineseChessFeedback.AUTO_PLAY_PAUSED -> R.string.feedback_auto_play_paused
            ChineseChessFeedback.AUTO_PLAY_RESUMED -> R.string.feedback_auto_play_resumed
            ChineseChessFeedback.STREAK_NEXT_GAME -> R.string.feedback_streak_next_game
            ChineseChessFeedback.ASSESSMENT_NEXT_GAME ->
                R.string.feedback_assessment_next_game
        },
    )

@Composable
private fun undoButtonText(state: ChineseChessGameUiState): String =
    state.undoRemaining?.let {
        stringResource(R.string.undo_remaining, it)
    } ?: stringResource(R.string.undo_unlimited)

@Composable
private fun hintButtonText(state: ChineseChessGameUiState): String =
    when {
        state.isHintThinking -> stringResource(R.string.calculating_hint)
        !state.canRequestHint && state.hintRemaining == 0 -> {
            stringResource(R.string.hint_not_available)
        }
        state.hintRemaining == null -> stringResource(R.string.hint_unlimited)
        else -> stringResource(R.string.hint_remaining, requireNotNull(state.hintRemaining))
    }

@Preview(
    widthDp = 960,
    heightDp = 540,
    showBackground = true,
)
@Composable
private fun ChineseChessGameScreenPreview() {
    ChineseChessGameScreen(
        state = previewGameState(),
        onSquareTap = {},
        onUndo = {},
        onHint = {},
        onResign = {},
        onRestart = {},
        onBack = {},
    )
}

private fun previewGameState(): ChineseChessGameUiState {
    val board = MutableList<ChineseChessPiece?>(90) { null }
    board[0] = ChineseChessPiece(ChineseChessPieceType.CHARIOT, ChineseChessSide.BLACK)
    board[4] = ChineseChessPiece(ChineseChessPieceType.GENERAL, ChineseChessSide.BLACK)
    board[85] = ChineseChessPiece(ChineseChessPieceType.GENERAL, ChineseChessSide.RED)
    board[89] = ChineseChessPiece(ChineseChessPieceType.CHARIOT, ChineseChessSide.RED)
    return ChineseChessGameUiState(board = board)
}
