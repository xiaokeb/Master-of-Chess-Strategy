package com.masterofchessstrategy.games.competition_mahjong.challenge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.masterofchessstrategy.data.MocsDatabase
import com.masterofchessstrategy.games.competition_mahjong.learning.CompetitionMahjongStorageEpochGate
import com.masterofchessstrategy.progress.EndgameRewardTotals
import com.masterofchessstrategy.settings.LocalDataWriterRegistry
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal val LocalCompetitionFanTraining = staticCompositionLocalOf<((String) -> Unit)?> { null }

/** 只传番种检索词，保留底层牌桌与回放位置，训练使用独立的进度仓库。 */
@Composable
internal fun CompetitionFanTrainingHost(
    database: MocsDatabase, writers: LocalDataWriterRegistry, soundEnabled: Boolean,
    content: @Composable () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf<String?>(null) }
    val open = remember { { value: String -> query = value } }
    CompositionLocalProvider(LocalCompetitionFanTraining provides open, content = content)
    query?.let { fan ->
        Dialog(onDismissRequest = { query = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            CompetitionMahjongChallengeProductionRoute(database, writers, soundEnabled, { query = null }, fan)
        }
    }
}

@Composable
internal fun CompetitionMahjongChallengeProductionRoute(database: MocsDatabase, writers: LocalDataWriterRegistry,
    soundEnabled: Boolean, onBack: () -> Unit, initialQuery: String = "") {
    val gate = remember(database) { CompetitionMahjongStorageEpochGate.forDatabase(database) }
    val epoch by gate.epoch.collectAsState()
    val repository = remember(database, epoch) { RoomCompetitionMahjongChallengeProgress(database, gate) }
    CompetitionMahjongChallengeRoute(onBack, repository = repository, ownerKey = "competition-mahjong-challenge-$epoch",
        soundEnabled = soundEnabled, onWriterReady = writers::register, initialQuery = initialQuery)
}

internal fun observeCompetitionChallengeRewards(database: MocsDatabase) = database.competitionMahjongChallengeProgressDao()
    .observePayload(CompetitionMahjongChallengeProgressCodec.MAX_BYTES)
    .map { bytes -> bytes?.let(CompetitionMahjongChallengeProgressCodec::decode)?.completedIds?.let(::competitionChallengeRewards)
        ?: EndgameRewardTotals() }
    .distinctUntilChanged()

internal fun competitionChallengeRewards(ids: Set<String>): EndgameRewardTotals {
    val completed = CompetitionMahjongChallengeLibrary.challenges.filter { it.id in ids }
    return EndgameRewardTotals(completed.size, completed.size, completed.sumOf { 10 shl it.level.ordinal })
}
