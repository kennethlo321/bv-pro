package dev.frost819.newbv.biliapi.http.entity.index

object IndexFilterArea {
    private val areaFilter =
        mapOf(
            -1 to "全部",
            1 to "中國大陸",
            2 to "日本",
            3 to "美國",
            4 to "英國",
            5 to "其他",
            6 to "中國港台",
            8 to "韓國",
            9 to "法國",
            10 to "泰國",
            13 to "西班牙",
            15 to "德國",
            35 to "意大利",
        )

    private val movieAreaIds =
        listOf(
            -1,
            1,
            6,
            3,
            28,
            9,
            4,
            15,
            10,
            35,
            13,
            5,
        )
    private val tvAreaIds =
        listOf(
            -1,
            1,
            2,
            3,
            4,
            10,
            5,
        )

    val movieAreas by lazy { movieAreaIds.associateWith { areaFilter[it]!! } }
    val tvAreas by lazy { tvAreaIds.associateWith { areaFilter[it]!! } }
}
