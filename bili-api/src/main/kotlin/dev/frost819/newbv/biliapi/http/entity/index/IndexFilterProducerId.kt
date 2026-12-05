package dev.frost819.newbv.biliapi.http.entity.index

object IndexFilterProducerId {
    private val producerIdFilter =
        mapOf(
            -1 to "全部",
            1 to "BBC",
            2 to "NHK",
            3 to "SKY",
            4 to "央視",
            5 to "ITV",
            6 to "歷史頻道",
            7 to "探索頻道",
            8 to "衛視",
            9 to "自製",
            10 to "ZDF",
            11 to "合作機構",
            12 to "國內其他",
            13 to "國外其他",
            14 to "國家地理",
            15 to "索尼",
            16 to "環球",
            17 to "派拉蒙",
            18 to "華納",
            19 to "迪士尼",
            20 to "HBO",
        )

    private val producerIdIds =
        listOf(
            -1,
            4,
            1,
            7,
            14,
            2,
            6,
            8,
            9,
            5,
            3,
            10,
            11,
            12,
            13,
            15,
            16,
            17,
            18,
            19,
            20,
        )

    val producerIds by lazy { producerIdIds.associateWith { producerIdFilter[it]!! } }
}
