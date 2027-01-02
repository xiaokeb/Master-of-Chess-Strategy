package com.masterofchessstrategy.games.competition_mahjong.challenge

import java.time.LocalDate
import kotlin.random.Random

object CompetitionMahjongChallenges {
    // WMO IDs follow the project fan map. References include exclusions, not just scored fans.
    private val fanNames = listOf(
        "大四喜", "大三元", "绿一色", "九莲宝灯", "四杠", "连七对",
        "十三幺", "清幺九", "小四喜", "小三元", "字一色", "四暗刻",
        "一色双龙会", "一色四同顺", "一色四节高", "一色四步高", "三杠", "混幺九",
        "七对", "七星不靠", "全双刻", "清一色", "一色三同顺", "一色三节高",
        "全大", "全中", "全小", "清龙", "三色双龙会", "一色三步高",
        "全带五", "三同刻", "三暗刻", "全不靠", "组合龙", "大于五",
        "小于五", "三风刻", "花龙", "推不倒", "三色三同顺", "三色三节高",
        "无番和", "妙手回春", "海底捞月", "杠上开花", "抢杠和", "双暗杠",
        "碰碰和", "混一色", "三色三步高", "五门齐", "全求人", "双箭刻",
        "全带幺", "不求人", "双明杠", "和绝张", "箭刻", "圈风刻",
        "门风刻", "门前清", "平和", "四归一", "双同刻", "双暗刻",
        "暗杠", "断幺", "一般高", "喜相逢", "连六", "老少副",
        "幺九刻", "明杠", "缺一门", "无字", "独听・边张", "独听・嵌张",
        "独听・单钓", "自摸", "花牌",
    )

    internal fun fanName(id: Int): String = fanNames[id - 1]

    // 只将经过编号和名称双重校验的计分项传给训练目录。
    internal fun trainingQuery(id: Int?, name: String): String? =
        if (id != null && id in 1..fanNames.size && name == fanName(id)) "#$id $name" else null

    // 复盘显示“#81 花牌”。粘贴整项时同时核对名称，避免错配后进入另一番种。
    private fun referencedFan(key: String): Int? {
        val text = key.drop(1).trimStart()
        val digits = text.takeWhile { it in '0'..'9' }
        val id = digits.toIntOrNull() ?: return null
        if (id !in 1..fanNames.size) return null
        val label = text.drop(digits.length).trimStart()
        return id.takeIf { label.isEmpty() || label == fanName(id) }
    }

    fun catalog(
        theme: CompetitionMahjongChallengeTheme? = null,
        level: CompetitionMahjongChallengeLevel? = null,
        query: String = "",
    ): List<CompetitionMahjongChallenge> {
        val key = buildString {
            for (char in query.trim()) append(when (char) {
                '＃' -> '#'
                in '０'..'９' -> '0' + (char - '０')
                else -> char
            })
        }
        val number = key.toIntOrNull()
        val fanId = if (key.startsWith("#")) referencedFan(key) ?: return emptyList() else null
        return CompetitionMahjongChallengeLibrary.challenges.filterIndexed { index, item ->
            (theme == null || item.theme == theme) && (level == null || item.level == level) && when {
                key.isEmpty() -> true
                fanId != null -> fanId in item.sourceFanIds
                number != null -> index + 1 == number
                else -> key in item.title || item.sourceFanIds.any { key in fanName(it) }
            }
        }
    }

    fun available(
        progress: CompetitionMahjongChallengeProgress,
        theme: CompetitionMahjongChallengeTheme? = null,
        level: CompetitionMahjongChallengeLevel? = null,
        query: String = "",
    ): List<CompetitionMahjongChallenge> = catalog(theme, level, query).filter { progress.isUnlocked(it.id) }

    fun daily(progress: CompetitionMahjongChallengeProgress, date: LocalDate): CompetitionMahjongChallenge {
        if (progress.dailyDate == date) return checkNotNull(
            CompetitionMahjongChallengeLibrary.challenge(checkNotNull(progress.dailyChallengeId)))
        val pool = available(progress)
        require(pool.isNotEmpty())
        val index = Math.floorMod(date.toEpochDay() + CompetitionMahjongChallengeLibrary.CONTENT_VERSION,
            pool.size.toLong()).toInt()
        return pool[index]
    }

    fun random(progress: CompetitionMahjongChallengeProgress, random: Random = Random.Default,
               theme: CompetitionMahjongChallengeTheme? = null,
               level: CompetitionMahjongChallengeLevel? = null, query: String = ""): CompetitionMahjongChallenge? {
        val pool = available(progress, theme, level, query)
        return if (pool.isEmpty()) null else pool[random.nextInt(pool.size)]
    }
}
