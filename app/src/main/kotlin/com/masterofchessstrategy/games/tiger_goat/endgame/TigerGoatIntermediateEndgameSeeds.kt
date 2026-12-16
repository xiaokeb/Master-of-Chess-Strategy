package com.masterofchessstrategy.games.tiger_goat.endgame

/** Original late-game positions, recorded as MOCT v2 seeds without action history. */
internal enum class TigerGoatIntermediateEndgameSeed(
    val id: String,
    val title: String,
    val goal: String,
    val maxActions: Int,
    val seed: String,
) {
    TRIPLE_CAPTURE(
        id = "triple-capture-pivot",
        title = "三跳破围",
        goal = "虎先，用同一只虎在本回合连续跳吃三只羊并获胜。",
        maxActions = 3,
        // Tigers: 2,6. Goats: 1,7,13,16,17,18,21,31,32,35.
        seed = "4d4f435402010101000c0002010000000102000000000002000002020200000200000000000000000002020000020000000b1392c9",
    ),
    QUADRUPLE_CAPTURE(
        id = "quadruple-capture-sweep",
        title = "四跳扫线",
        goal = "虎先，用同一只虎在本回合连续跳吃四只羊并获胜。",
        maxActions = 4,
        // Tigers: 9,23. Goats: 2,6,8,14,18,27,28,30,31,34,35.
        seed = "4d4f435402010101000b0000020000000200020100000000020000000200000000010000000202000202000002020000003eaff728",
    ),
}
