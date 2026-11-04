package com.cycling.core.network.qqmusic

import com.cycling.core.model.online.ChartUpdateFrequency
import com.cycling.core.model.online.OnlineSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 广场解析层的单测。
 *
 * 三段 JSON 是 2026-11-03 从 QQ 音乐实抓的**真实响应**（游客态，裁剪到解析层用到的字段），
 * 字段名、类型、层级都与线上一致 —— 这样字段改名会先在这里炸，而不是等到用户进广场看到空白。
 */
class QQMusicSquareParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    private fun parse(raw: String) = json.parseToJsonElement(raw).jsonObject

    @Test
    fun `推荐歌单映射成 SquarePlaylist`() {
        val page = QQMusicSquareParsing.parseRecommendFeed(parse(RECOMMEND_FEED))

        assertEquals(2, page.items.size)
        val first = page.items.first()
        assertEquals("7816574212", first.id)
        assertEquals("2026抖音热歌｜爆款神曲收听破亿", first.title)
        assertEquals(996682L, first.playCount)
        assertEquals(388, first.trackCount)
        assertEquals("个斑马滴", first.creatorName)
        assertTrue(first.coverUrl!!.startsWith("https://music-file.y.qq.com/"))
    }

    @Test
    fun `推荐歌单的翻页信息来自 HasMore 与 FromLimit`() {
        val page = QQMusicSquareParsing.parseRecommendFeed(parse(RECOMMEND_FEED))

        assertTrue(page.hasMore)
        // FromLimit 是 From 能取到的上限，也就是这一格的总量上限。
        assertEquals(400, page.total)
    }

    @Test
    fun `榜单映射成 QQMusicChart 并区分更新频率`() {
        val charts = QQMusicSquareParsing.parseCharts(parse(CHARTS))

        // 两个分组（巅峰榜 / 地区榜）平铺成一张列表。
        assertEquals(3, charts.size)
        val daily = charts.first { it.id == "62" }
        assertEquals("飙升榜", daily.title)
        assertEquals(ChartUpdateFrequency.DAILY, daily.updateFrequency)
        assertEquals("每日更新", daily.updateTip)
        assertEquals(100, daily.trackCount)
        assertEquals(18633712L, daily.listenCount)
        assertTrue(daily.coverUrl!!.startsWith("https://y.gtimg.cn/"))

        val weekly = charts.first { it.id == "26" }
        assertEquals(ChartUpdateFrequency.WEEKLY, weekly.updateFrequency)
    }

    @Test
    fun `榜单曲目映射成 MusicInfo 并带位次连续性`() {
        val page = QQMusicSquareParsing.parseChartTracks(parse(CHART_TRACKS), offset = 0)

        assertEquals(3, page.items.size)
        val first = page.items.first()
        assertEquals(OnlineSource.QQ, first.source)
        assertEquals("00255MYE3GNkZF", first.id)
        assertEquals("Hong Kong (feat. 王菲季候风)", first.title)
        assertEquals("The Weeknd", first.artist)
        assertEquals(216L, first.durationSeconds)
        assertTrue(
            first.coverUrl!!.startsWith("https://y.gtimg.cn/music/photo_new/T002R300x300M000")
        )
        // 指针：洛雪 tx 源脚本靠它取链。
        assertEquals("00255MYE3GNkZF", first.extras["mid"])
    }

    @Test
    fun `榜单曲目按 totalNum 判断还有没有下一页`() {
        val firstPage = QQMusicSquareParsing.parseChartTracks(parse(CHART_TRACKS), offset = 0)
        assertTrue(firstPage.hasMore)

        val lastPage = QQMusicSquareParsing.parseChartTracks(parse(CHART_TRACKS), offset = 297)
        assertTrue(!lastPage.hasMore)
    }

    private companion object {
        const val RECOMMEND_FEED = """{"Msg":"","List":[{"Playlist":{"basic":{"tid":7816574212,"title":"2026抖音热歌｜爆款神曲收听破亿","desc":"“给大家整理了2026抖音破亿播放神曲合集，全是全网刷屏的热门BGM。\n风格多样，首首耐听，不管是开车还是休息的时候都适合循环。\n喜欢听歌的朋友，赶紧收藏这条视频，随时点开收听！”","cover":{"id":0,"mid":"","small_url":"https://music-file.y.qq.com/songlist/u/oK4Aow4ioKol7z/2364d/f8fa03d9e3588f376e367438e5b7fabb1ece0d3b_149d57.jpg?imageView2/4/w/300/h/300","medium_url":"https://music-file.y.qq.com/songlist/u/oK4Aow4ioKol7z/2364d/f8fa03d9e3588f376e367438e5b7fabb1ece0d3b_149d57.jpg?imageView2/4/w/600/h/600","big_url":"https://music-file.y.qq.com/songlist/u/oK4Aow4ioKol7z/2364d/f8fa03d9e3588f376e367438e5b7fabb1ece0d3b_149d57.jpg?imageView2/4/w/600/h/600","default_url":"https://music-file.y.qq.com/songlist/u/oK4Aow4ioKol7z/2364d/f8fa03d9e3588f376e367438e5b7fabb1ece0d3b_149d57.jpg?imageView2/4/w/300/h/300"},"fav_cnt":3645,"play_cnt":996682,"song_cnt":388,"creator":{"uin":"1522531377","nick":"个斑马滴"},"is_official":false},"content":{"v_item":[]}},"WhereFrom":"干预","ext":null},{"Playlist":{"basic":{"tid":7345847699,"title":"励志华语：麻雀虽小，却很顽强","desc":"麻雀虽小，五脏俱全，平凡的东西平凡的人，我们和生活在城市中的麻雀一样。虽然渺小，但是五脏俱全。感情，思想，理想，令我们成为人群中的一只只麻雀。<br><br>有时候我们总想给自己找一个目标，去朝着那个目标奋斗，也给自己的拼命找一个合适的理由，却怎么也找不到，或许我们和麻雀的理由一样，奋斗不是为了什么目标，就仅仅只是为了活下去，渺小而又强大，脆弱而又顽强。<br><br><br>我们都是麻雀，在这个快节奏的城市中不断寻找着自我，想着自己能够通过自己的努力出人头地，为梦想忙碌的每个人，也应该都有明天。<br><br>逆境生长，教会我们很多道理。","cover":{"id":0,"mid":"","small_url":"http://qpic.y.qq.com/music_cover/j50Ihtp2h2UwaRgJuNjmR1f1wa9lg6DtnKduWvazIWlD5M9vm5cVrQ/300?n=1","medium_url":"http://qpic.y.qq.com/music_cover/j50Ihtp2h2UwaRgJuNjmR1f1wa9lg6DtnKduWvazIWlD5M9vm5cVrQ/600?n=1","big_url":"http://qpic.y.qq.com/music_cover/j50Ihtp2h2UwaRgJuNjmR1f1wa9lg6DtnKduWvazIWlD5M9vm5cVrQ/600?n=1","default_url":"http://qpic.y.qq.com/music_cover/j50Ihtp2h2UwaRgJuNjmR1f1wa9lg6DtnKduWvazIWlD5M9vm5cVrQ/300?n=1"},"fav_cnt":9917,"play_cnt":4151205,"song_cnt":157,"creator":{"uin":"987036132","nick":"是亦辰哟"},"is_official":false},"content":{"v_item":[]}},"WhereFrom":"干预","ext":null}],"HasMore":true,"FromLimit":400}"""

        const val CHARTS = """{"group":[{"groupId":0,"groupName":"巅峰榜","toplist":[{"topId":62,"recType":10005,"topType":0,"updateType":1,"title":"飙升榜","titleDetail":"飙升榜 第307天","intro":"1. 榜单定义：QQ音乐站内播放热度飙升最快的前100首歌曲。<br>2. 更新频率：每日更新。 <br>3. 排序依据：根据歌曲在QQ音乐移动端登陆用户中产生的完整播放日环比增长率进行排序。","cornerMark":0,"period":"2026-11-03","updateTime":"2026-11-03","listenNum":18633712,"totalNum":100,"updateTips":"每日更新","bannerText":"","headPicUrl":"http://y.gtimg.cn/music/photo_new/T003R500x500M0000012vCTR0ckyoQ.jpg","frontPicUrl":"http://y.gtimg.cn/music/photo_new/T003R300x300M000000JWrxx3gIVDs.jpg","mbFrontPicUrl":"http://y.gtimg.cn/music/photo_new/T002R300x300M0000034h3c72cswaP.jpg","song":[{"rank":1,"rankType":6,"rankValue":"52%","recType":0,"songId":101834242,"vid":"","albumMid":"0034h3c72cswaP","title":"연애의 조건 (LOVE OPTIONS) (恋爱的条件)","singerName":"BESTie (베스티)","singerMid":"003FtY7P4XArUx","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M0000034h3c72cswaP_2.jpg","mvid":0},{"rank":2,"rankType":6,"rankValue":"37%","recType":0,"songId":737899991,"vid":"","albumMid":"002yHto93jL6Ay","title":"내 이름을 불러줘 (Call My Name)","singerName":"TWS (투어스)","singerMid":"003I3S3R24SlCK","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000002yHto93jL6Ay_1.jpg","mvid":0}]},{"topId":26,"recType":10005,"topType":0,"updateType":1,"title":"热歌榜","titleDetail":"热歌榜 第307天","intro":"1.榜单定义：QQ音乐站内播放热度前300首歌曲。<br>2.更新频率：每日更新。<br>3.排序依据：按照歌曲在QQ音乐移动端登录用户中产生的完整播放，下载数，收藏数综合热度进行排名。","cornerMark":0,"period":"2026-11-03","updateTime":"2026-11-03","listenNum":19200000,"totalNum":300,"updateTips":"每日更新","bannerText":"","headPicUrl":"http://y.gtimg.cn/music/photo_new/T003R500x500M0000024YD8D2AehKu.jpg","frontPicUrl":"http://y.gtimg.cn/music/photo_new/T003R300x300M000003TexjZ1aqsIU.jpg","mbFrontPicUrl":"http://y.gtimg.cn/music/photo_new/T002R300x300M000003h24VO1pTh6K.jpg","song":[{"rank":1,"rankType":3,"rankValue":"0","recType":0,"songId":738493746,"vid":"","albumMid":"003h24VO1pTh6K","title":"Hong Kong (feat. 王菲季候风)","singerName":"The Weeknd","singerMid":"004YnseG2vQN7h","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000003h24VO1pTh6K_4.jpg","mvid":0},{"rank":2,"rankType":3,"rankValue":"0","recType":0,"songId":4829554,"vid":"","albumMid":"002JzRQD2zjvxG","title":"天龙八部之宿敌","singerName":"许嵩","singerMid":"000CK5xN3yZDJt","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000002JzRQD2zjvxG_3.jpg","mvid":0}]}]},{"groupId":1,"groupName":"地区榜","toplist":[{"topId":5,"recType":10005,"topType":0,"updateType":0,"title":"内地榜","titleDetail":"内地榜 第44周","intro":"QQ音乐每周播放热度最高的内地歌曲TOP100，发行期为90天内。","cornerMark":0,"period":"2026_44","updateTime":"2026-10-29","listenNum":1409345,"totalNum":100,"updateTips":"每周更新","bannerText":"","headPicUrl":"http://y.gtimg.cn/music/photo_new/T003R500x500M000001dZD5m4Jxo89.jpg","frontPicUrl":"http://y.gtimg.cn/music/photo_new/T003R300x300M0000000ZBjU37LXc5.jpg","mbFrontPicUrl":"http://y.gtimg.cn/music/photo_new/T003R300x300M0000000ZBjU37LXc5.jpg","song":[{"rank":1,"rankType":4,"rankValue":"0","recType":0,"songId":735602950,"vid":"","albumMid":"002QkDR22Z9UzB","title":"不知道说什么","singerName":"张靓颖","singerMid":"000aw4WC2EQYTv","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000002QkDR22Z9UzB_1.jpg","mvid":0},{"rank":2,"rankType":2,"rankValue":"1","recType":0,"songId":734215989,"vid":"","albumMid":"000QPAxd2ROzd8","title":"Baby's Horizon","singerName":"TF家族-张函瑞","singerMid":"003NQoVj1CWmN1","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000000QPAxd2ROzd8_1.jpg","mvid":0}]},{"topId":59,"recType":10005,"topType":0,"updateType":0,"title":"香港地区榜","titleDetail":"香港地区榜 第44周","intro":"QQ音乐每周播放热度最高的中国香港地区歌曲TOP100，发行期为180天内。","cornerMark":0,"period":"2026_44","updateTime":"2026-10-29","listenNum":916685,"totalNum":100,"updateTips":"每周更新","bannerText":"","headPicUrl":"http://y.gtimg.cn/music/photo_new/T003R500x500M000001VIcCk1kwH6N.jpg","frontPicUrl":"http://y.gtimg.cn/music/photo_new/T003R300x300M000000r7pn70anq37.jpg","mbFrontPicUrl":"http://y.gtimg.cn/music/photo_new/T003R300x300M000000r7pn70anq37.jpg","song":[{"rank":1,"rankType":3,"rankValue":"0","recType":0,"songId":666124541,"vid":"","albumMid":"002kIED92uw8L5","title":"玻璃","singerName":"Gareth.T","singerMid":"001xkyje0vmXFX","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000002kIED92uw8L5_1.jpg","mvid":0},{"rank":2,"rankType":3,"rankValue":"0","recType":0,"songId":726476108,"vid":"","albumMid":"002Cy8kL400ft2","title":"自由的你","singerName":"G.E.M.邓紫棋","singerMid":"001fNHEf1SFEFN","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000002Cy8kL400ft2_3.jpg","mvid":0}]}]}],"refreshInterval":1,"location":{"province":{"provinceID":0,"name":"","pinyin":""}}}"""

        const val CHART_TRACKS = """{"data":{"topId":26,"recType":10005,"topType":0,"updateType":1,"title":"热歌榜","intro":"1.榜单定义：QQ音乐站内播放热度前300首歌曲。<br>2.更新频率：每日更新。<br>3.排序依据：按照歌曲在QQ音乐移动端登录用户中产生的完整播放，下载数，收藏数综合热度进行排名。","period":"2026-11-03","updateTime":"2026-11-03","listenNum":19200000,"totalNum":300,"updateTips":"28首歌新上榜","headPicUrl":"http://y.gtimg.cn/music/photo_new/T003R500x500M0000024YD8D2AehKu.jpg","frontPicUrl":"http://y.gtimg.cn/music/photo_new/T003R300x300M000003TexjZ1aqsIU.jpg","mbFrontPicUrl":"http://y.gtimg.cn/music/photo_new/T002R300x300M000003h24VO1pTh6K.jpg","song":[{"rank":1,"rankType":3,"rankValue":"0","recType":0,"songId":738493746,"vid":"","albumMid":"003h24VO1pTh6K","title":"Hong Kong (feat. 王菲季候风)","singerName":"The Weeknd","singerMid":"004YnseG2vQN7h","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000003h24VO1pTh6K_4.jpg","mvid":0},{"rank":2,"rankType":3,"rankValue":"0","recType":0,"songId":4829554,"vid":"","albumMid":"002JzRQD2zjvxG","title":"天龙八部之宿敌","singerName":"许嵩","singerMid":"000CK5xN3yZDJt","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000002JzRQD2zjvxG_3.jpg","mvid":0},{"rank":3,"rankType":3,"rankValue":"0","recType":0,"songId":107439472,"vid":"","albumMid":"000dcZ9I1nzO62","title":"我好像在哪见过你","singerName":"薛之谦","singerMid":"002J4UUk29y8BY","songType":0,"uuidCnt":0,"cover":"https://y.gtimg.cn/music/photo_new/T002R300x300M000000dcZ9I1nzO62_1.jpg","mvid":0}]},"songInfoList":[{"id":738493746,"type":0,"mid":"00255MYE3GNkZF","name":"Hong Kong (feat. 王菲季候风)","title":"Hong Kong (feat. 王菲季候风)","subtitle":"","singer":[{"id":32617,"mid":"004YnseG2vQN7h","name":"The Weeknd","title":"The Weeknd","type":0,"uin":0,"pmid":""}],"album":{"id":106286018,"mid":"003h24VO1pTh6K","name":"Hong Kong (feat. 王菲季候风)","title":"Hong Kong (feat. 王菲季候风)","subtitle":"","time_public":"2026-10-31","pmid":"003h24VO1pTh6K_4"},"interval":216,"isonly":0,"language":5,"file":{"media_mid":"002SUU4E2XpGo6","size_24aac":0,"size_48aac":1319537,"size_96aac":2643376,"size_192ogg":4895417,"size_192aac":5244577,"size_128mp3":3473110,"size_320mp3":8681827,"size_ape":0,"size_flac":25405931,"size_dts":0,"size_try":960887,"try_begin":62515,"try_end":97031,"url":"","size_hires":0,"hires_sample":0,"hires_bitdepth":0,"b_30s":0,"e_30s":60000,"size_96ogg":2507431,"size_360ra":[],"size_dolby":0,"size_new":[150453075,25213845,64368071,8374734,0,16882699,27804834,2062223,25213845,6114547,0,0,0,0,0,0],"vm":[],"df":[]},"pay":{"pay_month":1,"price_track":200,"price_album":0,"pay_play":0,"pay_down":1,"pay_status":0,"time_free":0}},{"id":4829554,"type":0,"mid":"001bLkWD2EYA4P","name":"天龙八部之宿敌","title":"天龙八部之宿敌","subtitle":"《天龙八部3》网游主题曲","singer":[{"id":7221,"mid":"000CK5xN3yZDJt","name":"许嵩","title":"许嵩","type":0,"uin":0,"pmid":""}],"album":{"id":81614,"mid":"002JzRQD2zjvxG","name":"天龙八部之宿敌","title":"天龙八部之宿敌","subtitle":"《天龙八部3》网游主题曲","time_public":"2011-09-21","pmid":"002JzRQD2zjvxG_3"},"interval":264,"isonly":0,"language":0,"file":{"media_mid":"002AW4wE1YtsXz","size_24aac":0,"size_48aac":1612494,"size_96aac":3234906,"size_192ogg":6143227,"size_192aac":6395129,"size_128mp3":4229537,"size_320mp3":10573181,"size_ape":0,"size_flac":28869634,"size_dts":0,"size_try":960887,"try_begin":62085,"try_end":101183,"url":"","size_hires":0,"hires_sample":0,"hires_bitdepth":0,"b_30s":0,"e_30s":60000,"size_96ogg":3051979,"size_360ra":[],"size_dolby":0,"size_new":[168735860,28186092,71269444,10715298,0,21949536,34528918,2512044,28928669,7446226,0,0,27481127,0,0,0],"vm":[],"df":[]},"pay":{"pay_month":1,"price_track":200,"price_album":0,"pay_play":1,"pay_down":1,"pay_status":0,"time_free":0}},{"id":107439472,"type":0,"mid":"004VBMk71TdUuR","name":"我好像在哪见过你","title":"我好像在哪见过你","subtitle":"《精灵王座》动画电影主题曲","singer":[{"id":5062,"mid":"002J4UUk29y8BY","name":"薛之谦","title":"薛之谦","type":0,"uin":0,"pmid":""}],"album":{"id":1376305,"mid":"000dcZ9I1nzO62","name":"初学者","title":"初学者","subtitle":"《精灵王座》动画电影主题曲","time_public":"2016-07-18","pmid":"000dcZ9I1nzO62_1"},"interval":279,"isonly":0,"language":0,"file":{"media_mid":"002VQYsr4e74CW","size_24aac":0,"size_48aac":1699589,"size_96aac":3402967,"size_192ogg":6221368,"size_192aac":6751807,"size_128mp3":4467769,"size_320mp3":11169118,"size_ape":0,"size_flac":51856416,"size_dts":0,"size_try":960887,"try_begin":81119,"try_end":109862,"url":"","size_hires":0,"hires_sample":0,"hires_bitdepth":0,"b_30s":0,"e_30s":60000,"size_96ogg":3168435,"size_360ra":[],"size_dolby":15643497,"size_new":[170225987,0,0,11256994,0,22141066,0,2653164,26890567,0,15676568,52398382,29031561,0,0,0],"vm":[],"df":[]},"pay":{"pay_month":1,"price_track":200,"price_album":0,"pay_play":1,"pay_down":1,"pay_status":0,"time_free":0}}],"extInfoList":[],"songTagInfoList":null,"indexInfoList":null}"""
    }
}
