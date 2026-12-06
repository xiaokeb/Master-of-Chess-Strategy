package com.masterofchessstrategy.navigation

import com.masterofchessstrategy.engine.Difficulty
import com.masterofchessstrategy.engine.GameType
import com.masterofchessstrategy.challenge.TimedChallengeConfig
import com.masterofchessstrategy.challenge.StreakChallengeState
import com.masterofchessstrategy.challenge.StreakChallengeStateCodec
import com.masterofchessstrategy.challenge.AssessmentChallengeState
import com.masterofchessstrategy.challenge.AssessmentChallengeStateCodec
import com.masterofchessstrategy.custom.CustomPositionStateCodec
import com.masterofchessstrategy.custom.ChineseChessHandicapConfig

internal object AppDestination {
    const val HOME = "home"
    const val PROFILE = "profile"
    const val CHINESE_CHESS_MODES = "chinese-chess/modes"
    const val CHINESE_CHESS_DIFFICULTY = "chinese-chess/difficulty"
    const val CHINESE_CHESS_AUTO_PLAY_DIFFICULTY =
        "chinese-chess/auto-play/difficulty"
    const val CHINESE_CHESS_TUTORIAL = "chinese-chess/tutorial"
    const val CHINESE_CHESS_ENDGAMES = "chinese-chess/endgames"
    const val CHINESE_CHESS_EXTENSIONS = "chinese-chess/extensions"
    const val CHINESE_CHESS_TIMED_SETUP = "chinese-chess/extensions/timed/setup"
    const val TIMED_DIFFICULTY_ARGUMENT = "timedDifficultyCode"
    const val TIMED_SECONDS_ARGUMENT = "timedSeconds"
    const val CHINESE_CHESS_TIMED_GAME =
        "chinese-chess/extensions/timed/{$TIMED_DIFFICULTY_ARGUMENT}/" +
            "{$TIMED_SECONDS_ARGUMENT}"
    const val CHINESE_CHESS_STREAK_SETUP = "chinese-chess/extensions/streak/setup"
    const val STREAK_DIFFICULTY_ARGUMENT = "streakDifficultyCode"
    const val STREAK_STATE_ARGUMENT = "streakState"
    const val CHINESE_CHESS_STREAK_GAME =
        "chinese-chess/extensions/streak/{$STREAK_DIFFICULTY_ARGUMENT}/" +
            "{$STREAK_STATE_ARGUMENT}"
    const val CHINESE_CHESS_BLIND_SETUP = "chinese-chess/extensions/blind/setup"
    const val BLIND_DIFFICULTY_ARGUMENT = "blindDifficultyCode"
    const val CHINESE_CHESS_BLIND_GAME =
        "chinese-chess/extensions/blind/{$BLIND_DIFFICULTY_ARGUMENT}"
    const val CHINESE_CHESS_ASSESSMENT_SETUP = "chinese-chess/extensions/assessment/setup"
    const val ASSESSMENT_DIFFICULTY_ARGUMENT = "assessmentDifficultyCode"
    const val ASSESSMENT_STATE_ARGUMENT = "assessmentState"
    const val CHINESE_CHESS_ASSESSMENT_GAME =
        "chinese-chess/extensions/assessment/{$ASSESSMENT_DIFFICULTY_ARGUMENT}/" +
            "{$ASSESSMENT_STATE_ARGUMENT}"
    const val CHINESE_CHESS_OPENINGS = "chinese-chess/extensions/openings"
    const val OPENING_DIFFICULTY_ARGUMENT = "openingDifficultyCode"
    const val OPENING_POSITION_ARGUMENT = "openingPosition"
    const val CHINESE_CHESS_OPENING_AUTO_PLAY =
        "chinese-chess/extensions/openings/auto/{$OPENING_DIFFICULTY_ARGUMENT}/" +
            "{$OPENING_POSITION_ARGUMENT}"
    const val CHINESE_CHESS_CUSTOM_SETUP = "chinese-chess/extensions/custom/setup"
    const val CHINESE_CHESS_HANDICAP_SETUP = "chinese-chess/handicap/setup"
    const val HANDICAP_DIFFICULTY_ARGUMENT = "handicapDifficulty"
    const val HANDICAP_VARIANT_ARGUMENT = "handicapVariant"
    const val CHINESE_CHESS_HANDICAP_GAME =
        "chinese-chess/handicap/game/{$HANDICAP_DIFFICULTY_ARGUMENT}/{$HANDICAP_VARIANT_ARGUMENT}"
    const val CUSTOM_DIFFICULTY_ARGUMENT = "customDifficultyCode"
    const val CUSTOM_POSITION_ARGUMENT = "customPosition"
    const val CHINESE_CHESS_CUSTOM_GAME =
        "chinese-chess/extensions/custom/{$CUSTOM_DIFFICULTY_ARGUMENT}/" +
            "{$CUSTOM_POSITION_ARGUMENT}"
    const val ENDGAME_LEVEL_ARGUMENT = "levelId"
    const val CHINESE_CHESS_ENDGAME_GAME =
        "chinese-chess/endgames/{$ENDGAME_LEVEL_ARGUMENT}"
    const val CHINESE_CHESS_GAME = "chinese-chess/game"
    const val LANZHOU_TRADITIONAL_MODES = "lanzhou-traditional/modes"
    const val GO_MODES = "go/modes"
    const val LANZHOU_MAHJONG_MODES = "lanzhou-mahjong/modes"
    const val LANZHOU_MAHJONG_LEARNING = "lanzhou-mahjong/learning"
    const val LANZHOU_MAHJONG_OPEN_ARGUMENT = "lanzhouMahjongOpenMode"
    const val LANZHOU_MAHJONG_GAME = "lanzhou-mahjong/game/{$LANZHOU_MAHJONG_OPEN_ARGUMENT}"
    const val GO_LOCAL_GAME = "go/local-game"
    const val GO_AI_SETUP = "go/ai/setup"
    const val GO_AI_MATCH_ARGUMENT = "goAiMatchId"
    const val GO_AI_MATCH = "go/ai/match/{$GO_AI_MATCH_ARGUMENT}"
    const val GO_TUTORIAL = "go/tutorial"
    const val GO_ENDGAMES = "go/endgames"
    const val GO_OPENING_STUDY = "go/opening-study"
    const val GO_LESSON_ARGUMENT = "goLessonId"
    const val GO_PRACTICE_ARGUMENT = "goPracticeId"
    const val GO_LESSON_PRACTICE = "go/tutorial/{$GO_LESSON_ARGUMENT}/practice/{$GO_PRACTICE_ARGUMENT}"
    const val COMPETITION_MAHJONG_MODES = "competition-mahjong/modes"
    const val COMPETITION_MAHJONG_TUTORIAL = "competition-mahjong/tutorial"
    const val COMPETITION_MAHJONG_VIEWER = "competitionViewer"
    const val COMPETITION_MAHJONG_FORMAL = "competition-mahjong/formal/{$COMPETITION_MAHJONG_VIEWER}"
    const val COMPETITION_MAHJONG_ARCHIVE = "competitionAutoArchive"
    const val COMPETITION_MAHJONG_AUTO = "competition-mahjong/auto/{$COMPETITION_MAHJONG_VIEWER}/{$COMPETITION_MAHJONG_ARCHIVE}"
    const val COMPETITION_MAHJONG_CHALLENGE = "competition-mahjong/challenge"
    const val LANZHOU_FANGQI_GAME = "lanzhou-fangqi/game"
    const val LANZHOU_FANGQI_LEARNING = "lanzhou-fangqi/learning"
    const val LANZHOU_FANGQI_ENDGAME = "lanzhou-fangqi/endgame"
    const val LANZHOU_FANGQI_AI_ENTRY = "lanzhou-fangqi/ai-entry"
    const val LANZHOU_FANGQI_SAVED_ID = "fangqiSavedIdHex"
    const val LANZHOU_FANGQI_FORMAL = "fangqiFormal"
    const val LANZHOU_FANGQI_SAVED_GAME = "lanzhou-fangqi/saved/{$LANZHOU_FANGQI_SAVED_ID}/{$LANZHOU_FANGQI_FORMAL}"
    const val TIGER_GOAT_LOCAL_GAME = "tiger-goat/local-game"
    const val AI_DIFFICULTY_ARGUMENT = "difficultyCode"
    const val CHINESE_CHESS_AI_GAME =
        "chinese-chess/ai-game/{$AI_DIFFICULTY_ARGUMENT}"
    const val CHINESE_CHESS_AUTO_PLAY_GAME =
        "chinese-chess/auto-play/{$AI_DIFFICULTY_ARGUMENT}"
    const val SETTINGS = "settings"
    const val OPEN_SOURCE_LICENSES = "settings/open-source-licenses"
    const val GAME_RECORDS = "records"
    const val GAME_RECORD_ID_ARGUMENT = "recordId"
    const val CHINESE_CHESS_RECORD = "records/{$GAME_RECORD_ID_ARGUMENT}"
    const val GO_RECORD = "go/records/{$GAME_RECORD_ID_ARGUMENT}"
    const val FANGQI_RECORD = "fangqi/records/{$GAME_RECORD_ID_ARGUMENT}"
    const val TIGER_GOAT_RECORD = "tiger-goat/records/{$GAME_RECORD_ID_ARGUMENT}"

    fun chineseChessAiGame(difficulty: Difficulty): String =
        "chinese-chess/ai-game/" + difficulty.code

    fun competitionMahjongAuto(viewer: Int, archive: Boolean): String =
        "competition-mahjong/auto/$viewer/$archive"

    fun lanzhouFangqiSavedGame(sessionId: String, formal: Boolean): String {
        val bytes = sessionId.toByteArray(Charsets.UTF_8)
        require(sessionId.isNotBlank() && sessionId.length <= 64 && bytes.toString(Charsets.UTF_8) == sessionId)
        val hex = "0123456789abcdef"
        val encoded = buildString(bytes.size * 2) {
            bytes.forEach { append(hex[(it.toInt() ushr 4) and 15]); append(hex[it.toInt() and 15]) }
        }
        return "lanzhou-fangqi/saved/$encoded/${if (formal) 1 else 0}"
    }

    fun chineseChessHandicapGame(difficulty: Difficulty, variant: String): String {
        ChineseChessHandicapConfig.initialState(variant)
        return "chinese-chess/handicap/game/${difficulty.code}/$variant"
    }

    fun chineseChessAutoPlayGame(difficulty: Difficulty): String =
        "chinese-chess/auto-play/" + difficulty.code

    fun chineseChessRecord(recordId: String): String {
        require(recordId.isNotBlank() && '/' !in recordId)
        return "records/$recordId"
    }

    fun fangqiRecord(recordId: String): String {
        require(recordId.isNotBlank() && recordId.length <= 64)
        return "fangqi/records/" + java.net.URLEncoder.encode(recordId, "UTF-8").replace("+", "%20")
    }

    fun tigerGoatRecord(recordId: String): String {
        require(recordId.isNotBlank() && recordId.length <= 64)
        return "tiger-goat/records/" + java.net.URLEncoder.encode(recordId, "UTF-8").replace("+", "%20")
    }

    fun goRecord(recordId: String): String {
        require(recordId.isNotBlank() && recordId.length <= 64)
        // Legacy Go IDs need not be hashes; preserve valid IDs containing route separators.
        return "go/records/" + java.net.URLEncoder.encode(recordId, "UTF-8").replace("+", "%20")
    }

    fun goAiMatch(matchId: String): String {
        require(matchId.isNotBlank() && '\u0000' !in matchId && matchId.toByteArray(Charsets.UTF_8).size <= 128)
        return "go/ai/match/" + java.net.URLEncoder.encode(matchId, "UTF-8").replace("+", "%20")
    }

    fun goLessonPractice(link: com.masterofchessstrategy.games.go.GoLessonPracticeLink): String =
        "go/tutorial/${link.lessonId}/practice/${link.puzzleId}"

    fun chineseChessEndgame(levelId: String): String {
        require(levelId.isNotBlank() && '/' !in levelId)
        return "chinese-chess/endgames/$levelId"
    }

    fun chineseChessCustomGame(difficulty: Difficulty, position: ByteArray): String =
        "chinese-chess/extensions/custom/${difficulty.code}/" +
            CustomPositionStateCodec.encode(position)

    fun chineseChessTimedGame(difficulty: Difficulty, secondsPerMove: Int): String {
        TimedChallengeConfig.sessionVariant(secondsPerMove)
        return "chinese-chess/extensions/timed/${difficulty.code}/$secondsPerMove"
    }

    fun chineseChessStreakGame(
        difficulty: Difficulty,
        state: StreakChallengeState,
    ): String =
        "chinese-chess/extensions/streak/${difficulty.code}/" +
            StreakChallengeStateCodec.encode(state)

    fun chineseChessBlindGame(difficulty: Difficulty): String =
        "chinese-chess/extensions/blind/${difficulty.code}"

    fun chineseChessAssessmentGame(
        difficulty: Difficulty,
        state: AssessmentChallengeState,
    ): String =
        "chinese-chess/extensions/assessment/${difficulty.code}/" +
            AssessmentChallengeStateCodec.encode(state)

    fun chineseChessOpeningAutoPlay(
        difficulty: Difficulty,
        position: ByteArray,
    ): String =
        "chinese-chess/extensions/openings/auto/${difficulty.code}/" +
            CustomPositionStateCodec.encode(position)
}

/** Five first-level cards required by the product layout. */
internal enum class HomeGameEntry(
    val gameTypes: Set<GameType>,
    val isAvailable: Boolean,
) {
    CHINESE_CHESS(setOf(GameType.CHINESE_CHESS), true),
    GO(setOf(GameType.GO), true),
    STANDARD_MAHJONG(setOf(GameType.STANDARD_MAHJONG), true),
    LANZHOU_MAHJONG(setOf(GameType.LANZHOU_MAHJONG), true),
    LANZHOU_TRADITIONAL(
        setOf(GameType.LANZHOU_SQUARE_CHESS, GameType.TIGER_AND_GOAT),
        true,
    ),
}

internal enum class ChineseChessMode(
    val destination: ModeDestination,
) {
    LOCAL_TWO_PLAYER(ModeDestination.GAME),
    HUMAN_VS_AI(ModeDestination.DIFFICULTY),
    AI_AUTO_PLAY(ModeDestination.AUTO_PLAY_DIFFICULTY),
    ENDGAME(ModeDestination.ENDGAME_CATALOG),
    TUTORIAL(ModeDestination.TUTORIAL),
    EXTENSIONS(ModeDestination.EXTENSIONS),
}

internal enum class ModeDestination {
    GAME,
    DIFFICULTY,
    AUTO_PLAY_DIFFICULTY,
    TUTORIAL,
    ENDGAME_CATALOG,
    EXTENSIONS,
    LOCKED,
}

/** Difficulty remains locked until its documented prerequisite is implemented. */
internal data class DifficultyEntry(
    val difficulty: Difficulty,
    val isUnlocked: Boolean,
    val isPlayable: Boolean,
)

internal fun chineseChessDifficulties(
    tutorialCompleted: Boolean,
    winsByDifficulty: Map<Difficulty, Int> = emptyMap(),
): List<DifficultyEntry> =
    Difficulty.entries.map { difficulty ->
        val isUnlocked = tutorialCompleted && when (difficulty) {
            Difficulty.EASY -> true
            Difficulty.MEDIUM -> (winsByDifficulty[Difficulty.EASY] ?: 0) >= 10
            Difficulty.HARD -> (winsByDifficulty[Difficulty.MEDIUM] ?: 0) >= 15
            Difficulty.MASTER -> (winsByDifficulty[Difficulty.HARD] ?: 0) >= 20
        }
        DifficultyEntry(
            difficulty = difficulty,
            isUnlocked = isUnlocked,
            isPlayable = isUnlocked,
        )
    }
