package com.aritxonly.myhypermodifier

import kotlin.math.abs

internal enum class MeituanPageKind(
    val logName: String,
    val isSecondary: Boolean,
    val fallbackLabels: List<String>,
) {
    HOME(
        logName = "美团",
        isSecondary = false,
        fallbackLabels = listOf("首页", "视频", "小团", "购物车", "我的"),
    ),
    TAKEOUT(
        logName = "美团外卖",
        isSecondary = true,
        fallbackLabels = listOf("外卖", "神券", "订单", "我的"),
    ),
    TUANGOU(
        logName = "美团团购",
        isSecondary = true,
        fallbackLabels = listOf("团购", "神券", "订单"),
    ),
    SHANGOU(
        logName = "美团闪购",
        isSecondary = true,
        fallbackLabels = listOf("闪购", "超市", "领优惠", "购物车", "订单"),
    ),
    DRUG(
        logName = "美团买药",
        isSecondary = true,
        fallbackLabels = listOf("首页", "问医生", "订单", "我的"),
    ),
    MOVIE(
        logName = "美团电影演出",
        isSecondary = true,
        fallbackLabels = listOf("电影", "演出", "视频", "我的"),
    ),
    LEGWORK(
        logName = "美团跑腿",
        isSecondary = true,
        fallbackLabels = listOf("帮我送", "订单", "我的"),
    ),
    HOTEL_TRAVEL(
        logName = "美团酒店旅行",
        isSecondary = true,
        fallbackLabels = listOf("酒店旅行", "收藏", "行程订单", "我的"),
    ),
    MRN_CHANNEL(
        logName = "美团频道",
        isSecondary = true,
        fallbackLabels = listOf("首页", "发现", "订单", "我的"),
    ),
    MSC(
        logName = "美团小程序",
        isSecondary = true,
        fallbackLabels = listOf("首页", "分类", "购物车", "订单", "我的"),
    ),
}

internal enum class MeituanIconCategory {
    HOME,
    VIDEO,
    ASSISTANT,
    CART_OR_ORDER,
    DISCOVER_OR_COUPON,
    FAVORITE_OR_SEARCH,
    SCHEDULE_OR_DELIVERY,
    MINE,
}

/** Pure policy layer for Meituan home and secondary sub-page bottom navigation. */
internal object MeituanNavigationPolicy {
    const val PACKAGE_NAME = "com.sankuai.meituan"
    const val TESTED_VERSION = "12.71.402"

    const val HOME_ACTIVITY = "com.meituan.android.pt.homepage.activity.MainActivity"
    const val TAKEOUT_ACTIVITY = "com.sankuai.waimai.business.page.homepage.TakeoutActivity"
    const val TUANGOU_ACTIVITY = "com.meituan.android.mtgb.business.main.MTGMainActivity"
    const val SHANGOU_ACTIVITY = "com.sankuai.waimai.store.poi.list.newp.PoiVerticalityHomeActivity"
    const val DRUG_ACTIVITY = "com.sankuai.waimai.store.drug.home.NewDrugHomeActivity"
    const val MOVIE_ACTIVITY = "com.meituan.android.movie.MovieMainActivity"
    const val LEGWORK_ACTIVITY = "com.meituan.android.legwork.ui.abactivity.LegworkMainActivity"
    const val LEGWORK_SEND_ONE_MORE_ACTIVITY =
        "com.meituan.android.legwork.ui.activity.ToSendOneMoreActivity"
    const val HOTEL_TRAVEL_ACTIVITY = "com.meituan.android.hotel.reuse.htchomepage.HtcHomepageActivity"
    const val FOOD_MRN_ACTIVITY = "com.meituan.android.food.homepage.FoodHomeMRNActivity"
    const val MRN_BASE_ACTIVITY = "com.meituan.android.mrn.container.MRNBaseActivity"
    const val MRNX_STANDARD_ACTIVITY = "com.meituan.android.mrnx.container.MRNXStandardActivity"
    const val HT_MRN_BASE_ACTIVITY = "com.meituan.traveltools.mrncontainer.HTMRNBaseActivity"
    const val MSC_ACTIVITY = "com.meituan.msc.modules.container.MSCActivity"

    const val HOME_TAB_BLOCK_CLASS = "com.meituan.android.pt.homepage.tab.TabBlockV2"
    const val HOME_OLDER_TAB_BLOCK_CLASS = "com.meituan.android.pt.homepage.older.bottomTab.OlderTabBlock"
    const val TUANGOU_TAB_BAR_CLASS = "com.meituan.android.mtgb.business.bottomtab.b"
    const val LEGWORK_FAKE_TAB_CLASS = "com.meituan.android.legwork.ui.view.FakeTabLayout"
    const val MSC_TAB_BAR_CLASS = "com.meituan.msc.modules.page.view.tab.c"
    const val MSC_TAB_ITEM_CLASS = "com.meituan.msc.modules.page.view.tab.e"

    private val ACTIVITY_TO_PAGE = mapOf(
        HOME_ACTIVITY to MeituanPageKind.HOME,
        TAKEOUT_ACTIVITY to MeituanPageKind.TAKEOUT,
        TUANGOU_ACTIVITY to MeituanPageKind.TUANGOU,
        SHANGOU_ACTIVITY to MeituanPageKind.SHANGOU,
        DRUG_ACTIVITY to MeituanPageKind.DRUG,
        MOVIE_ACTIVITY to MeituanPageKind.MOVIE,
        LEGWORK_ACTIVITY to MeituanPageKind.LEGWORK,
        LEGWORK_SEND_ONE_MORE_ACTIVITY to MeituanPageKind.LEGWORK,
        HOTEL_TRAVEL_ACTIVITY to MeituanPageKind.HOTEL_TRAVEL,
        FOOD_MRN_ACTIVITY to MeituanPageKind.MRN_CHANNEL,
        MRN_BASE_ACTIVITY to MeituanPageKind.MRN_CHANNEL,
        MRNX_STANDARD_ACTIVITY to MeituanPageKind.MRN_CHANNEL,
        HT_MRN_BASE_ACTIVITY to MeituanPageKind.MRN_CHANNEL,
        MSC_ACTIVITY to MeituanPageKind.MSC,
    )

    private val PRODUCT_ACTION_HINTS = listOf(
        "立即抢购", "立即购买", "立即下单", "去结算", "提交订单", "加入购物车",
        "选座购票", "立即预订", "领券购买", "特惠抢购", "客服", "商家", "店铺",
        "买单", "去支付", "立即支付", "确认", "取消", "重置", "筛选", "分享",
        "导航", "电话", "联系", "到店", "抢购",
    )

    private val CHANNEL_TAB_HINTS = listOf(
        "首页", "美食", "推荐", "发现", "逛逛", "必吃", "榜", "排行", "神券",
        "特惠", "团购", "优惠", "视频", "收藏", "浏览", "行程", "订单", "购物",
        "消息", "我的", "分类", "附近", "地图", "酒店", "旅行", "门票", "玩乐",
        "探店", "好店", "快闪", "超市", "秒杀",
    )

    private val NON_CHANNEL_MRN_TOKENS = listOf(
        "detail", "order", "pay", "checkout", "submit", "search", "comment",
        "review", "dialog", "popup", "login", "passport", "address", "setting",
        "chat", "im_", "im-", "photo", "preview", "album", "invoice", "refund",
        "feedback", "help", "map", "coupon-detail", "dealdetail", "poidetail",
    )

    fun resolvePageKind(classHierarchyNames: Sequence<String>): MeituanPageKind? {
        for (name in classHierarchyNames) {
            ACTIVITY_TO_PAGE[name]?.let { return it }
        }
        return null
    }

    /**
     * `MRNBaseActivity` hosts both channel homepages with independent bottom tab bars (such as
     * Food: `mrn_biz=meishi&mrn_entry=food-home&mrn_component=MeishiHome`) and transient detail /
     * checkout screens. Reject obvious non-channel routes in O(1) before touching the view tree.
     */
    fun shouldInspectMrnIntent(
        biz: String?,
        entry: String?,
        component: String?,
    ): Boolean {
        if (isFoodMrnIntent(biz, entry, component)) return true
        val combined = listOfNotNull(entry, component)
            .joinToString(" ")
            .lowercase()
        if (combined.isEmpty()) return true
        if (combined.contains("home") || combined.contains("index") ||
            combined.contains("main") || combined.contains("channel") ||
            combined.contains("tab")
        ) {
            return true
        }
        return NON_CHANNEL_MRN_TOKENS.none(combined::contains)
    }

    fun isFoodMrnIntent(
        biz: String?,
        entry: String?,
        component: String?,
    ): Boolean {
        if (biz.equals("meishi", ignoreCase = true) || biz.equals("food", ignoreCase = true)) {
            val e = entry.orEmpty().lowercase()
            val c = component.orEmpty().lowercase()
            if (e.isEmpty() && c.isEmpty()) return true
            if (e.contains("home") || c.contains("home") || e.contains("index") || c.contains("index")) {
                return true
            }
        }
        return false
    }

    /**
     * Meituan does not implement system dark mode: all channels remain light-themed even when
     * Android enters night mode (`UI_MODE_NIGHT_YES`). Only the Home Video tab has a dark canvas.
     */
    fun resolveDarkTheme(
        page: MeituanPageKind,
        homeTabName: String?,
        tabLabel: String?,
    ): Boolean = page == MeituanPageKind.HOME && isHomeVideoTab(homeTabName, tabLabel)

    fun looksLikeChannelTabBar(labels: Collection<String>): Boolean {
        var hits = 0
        for (raw in labels) {
            val normalized = normalizeRawLabel(raw)
            if (normalized.isEmpty()) continue
            if (CHANNEL_TAB_HINTS.any(normalized::contains)) {
                hits++
                if (hits >= 2) return true
            }
        }
        return false
    }

    fun isPageEnabled(
        page: MeituanPageKind,
        moduleHooksEnabled: Boolean,
        meituanEnabled: Boolean,
        secondaryEnabled: Boolean,
    ): Boolean {
        if (!moduleHooksEnabled || !meituanEnabled) return false
        return !page.isSecondary || secondaryEnabled
    }

    fun normalizeRawLabel(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val cleaned = raw
            .replace("\u200B", "")
            .replace('\n', ' ')
            .trim()
            .replace(Regex("\\s+"), " ")
        if (cleaned.isEmpty()) return ""
        return cleaned
            .substringBefore("，")
            .substringBefore(",")
            .trim()
    }

    fun resolveTabLabel(
        page: MeituanPageKind,
        rawLabel: String?,
        index: Int,
    ): String {
        val normalized = normalizeRawLabel(rawLabel)
        if (normalized.isNotEmpty()) {
            return when {
                page == MeituanPageKind.HOME &&
                    (normalized == "回顶部" || normalized == "回到顶部") -> "首页"
                page == MeituanPageKind.TAKEOUT && normalized == "外卖首页" -> "外卖"
                page == MeituanPageKind.HOTEL_TRAVEL && normalized == "收藏/浏览" -> "收藏"
                page == MeituanPageKind.HOTEL_TRAVEL && normalized == "行程/订单" -> "行程"
                page == MeituanPageKind.DRUG && normalized.contains("健康管家") -> "健康管家"
                else -> normalized
            }
        }
        return page.fallbackLabels.getOrElse(index) { "入口 ${index + 1}" }
    }

    fun isHomeVideoTab(tabName: String?, label: String?): Boolean {
        if (tabName.equals("video", ignoreCase = true)) return true
        val normalized = normalizeRawLabel(label).lowercase()
        return normalized.contains("视频") || normalized == "video"
    }

    fun isHomeCartTab(tabName: String?, label: String?): Boolean {
        if (tabName.equals("cart", ignoreCase = true)) return true
        val normalized = normalizeRawLabel(label).lowercase()
        return normalized.contains("购物") || normalized == "cart"
    }

    fun isMscCartTab(pagePath: String?, label: String?): Boolean {
        val path = pagePath.orEmpty().lowercase()
        if (path.contains("cart")) return true
        val normalized = normalizeRawLabel(label).lowercase()
        return normalized.contains("购物") || normalized == "cart"
    }

    fun inferMscLabelFromPagePath(pagePath: String?, index: Int = 0): String? {
        val path = pagePath.orEmpty().lowercase()
        if (path.isEmpty()) return null
        return when {
            path.contains("cart") -> "购物车"
            path.contains("category") || path.contains("classify") || path.contains("cate") -> "分类"
            path.contains("vip") || path.contains("member") || path.contains("plus") ||
                path.contains("card") || path.contains("coupon") || path.contains("promo") ||
                path.contains("activity") -> "会员"
            path.contains("order") -> "订单"
            path.contains("mine") || path.contains("user") || path.contains("/my") -> "我的"
            index == 0 && (path.contains("home") || path.contains("index")) -> "首页"
            index > 0 -> "会员"
            else -> null
        }
    }

    fun isBottomAnchoredBar(
        top: Int,
        bottom: Int,
        width: Int,
        rootWidth: Int,
        rootHeight: Int,
        density: Float,
    ): Boolean {
        if (rootWidth <= 0 || rootHeight <= 0 || width <= 0) return false
        val safeDensity = density.takeIf { it.isFinite() && it > 0f } ?: 1f
        val height = bottom - top
        val minHeightPx = (36f * safeDensity).toInt()
        val maxHeightPx = (128f * safeDensity).toInt()
        val bottomMarginTolerancePx = (48f * safeDensity).toInt()
        return width >= (rootWidth * 0.85f).toInt() &&
            height in minHeightPx..maxHeightPx &&
            top >= (rootHeight * 0.70f).toInt() &&
            bottom >= rootHeight - bottomMarginTolerancePx &&
            bottom <= rootHeight + (16f * safeDensity).toInt()
    }

    fun looksLikeProductActionBar(labels: Collection<String>): Boolean {
        var hits = 0
        for (raw in labels) {
            val normalized = normalizeRawLabel(raw)
            if (normalized.isEmpty()) continue
            if (PRODUCT_ACTION_HINTS.any(normalized::contains)) {
                hits++
                if (hits >= 2) return true
            }
        }
        return false
    }

    fun areEquallySpacedRow(
        bounds: List<IntRange>,
        barWidth: Int,
    ): Boolean {
        if (bounds.size !in 2..6 || barWidth <= 0) return false
        val sorted = bounds.sortedBy { it.first }
        val expectedWidth = barWidth.toFloat() / sorted.size
        val widthsOk = sorted.all { range ->
            val width = range.last - range.first
            width > 0 && abs(width - expectedWidth) <= expectedWidth * 0.45f
        }
        if (!widthsOk) return false
        val totalSpan = sorted.last().last - sorted.first().first
        return totalSpan >= (barWidth * 0.72f).toInt()
    }

    fun iconCategoryForLabel(
        label: String,
        page: MeituanPageKind,
        index: Int,
    ): MeituanIconCategory {
        val normalized = normalizeRawLabel(label).lowercase()
        if (index == 0) {
            return if (page == MeituanPageKind.LEGWORK) {
                MeituanIconCategory.SCHEDULE_OR_DELIVERY
            } else {
                MeituanIconCategory.HOME
            }
        }
        return when {
            normalized.contains("演出") -> MeituanIconCategory.DISCOVER_OR_COUPON
            normalized.contains("视频") || normalized.contains("电影") ||
                normalized.contains("影院") ->
                MeituanIconCategory.VIDEO
            normalized.contains("小团") || normalized.contains("消息") ||
                normalized.contains("问医生") || normalized.contains("ai") ||
                normalized.contains("客服") || normalized.contains("助手") ||
                normalized.contains("管家") ->
                MeituanIconCategory.ASSISTANT
            normalized.contains("购物") || normalized.contains("订单") ||
                normalized.contains("商城") || normalized.contains("cart") ->
                MeituanIconCategory.CART_OR_ORDER
            normalized.contains("档案") -> MeituanIconCategory.SCHEDULE_OR_DELIVERY
            page == MeituanPageKind.MRN_CHANNEL && normalized.contains("发现") ->
                MeituanIconCategory.FAVORITE_OR_SEARCH
            normalized.contains("神券") || normalized.contains("团购") ||
                normalized.contains("分类") || normalized.contains("发现") ||
                normalized.contains("闪购") || normalized.contains("超市") ||
                normalized.contains("优惠") || normalized.contains("领券") ||
                normalized.contains("必吃") || normalized.contains("特惠") ||
                normalized.contains("秒杀") || normalized.contains("逛逛") ||
                normalized.contains("会员") || normalized.contains("补贴") ||
                normalized.contains("满") || normalized.contains("减") ||
                normalized.contains("折") || normalized.contains("抢") ||
                normalized.contains("省") || normalized.contains("领") ||
                normalized.contains("自由") || normalized.contains("好物") ||
                normalized.contains("爆款") || normalized.contains("精选") ->
                MeituanIconCategory.DISCOVER_OR_COUPON
            normalized.contains("收藏") || normalized.contains("浏览") ||
                normalized.contains("搜索") || normalized.contains("商家") ||
                normalized.contains("排行") || normalized.contains("榜单") ||
                normalized.contains("附近") || normalized.contains("探店") ||
                normalized.contains("好店") || normalized.contains("吃什么") ||
                normalized.contains("种草") ->
                MeituanIconCategory.FAVORITE_OR_SEARCH
            normalized.contains("行程") || normalized.contains("帮我") ||
                normalized.contains("跑腿") || normalized.contains("快闪") ->
                MeituanIconCategory.SCHEDULE_OR_DELIVERY
            normalized.contains("我的") || normalized.contains("个人") ||
                normalized.contains("家庭") || normalized.contains("成员") ->
                MeituanIconCategory.MINE
            index == 1 -> MeituanIconCategory.DISCOVER_OR_COUPON
            index == 2 -> MeituanIconCategory.FAVORITE_OR_SEARCH
            index == 3 -> MeituanIconCategory.CART_OR_ORDER
            else -> MeituanIconCategory.MINE
        }
    }
}
