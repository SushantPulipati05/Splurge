package dev.sushnt.splurge.widget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import dev.sushnt.splurge.MainActivity
import dev.sushnt.splurge.R
import dev.sushnt.splurge.container
import dev.sushnt.splurge.data.Category
import dev.sushnt.splurge.data.Money
import dev.sushnt.splurge.data.initialsOf

// =================================================================== Shared

private fun c(argb: Int) = ColorProvider(Color(argb))
private val Card = c(WColors.CARD)

/** Opens the app at a screen: "home", "add" or "split/<id>". */
private fun openApp(context: Context, path: String) =
    actionStartActivity(
        Intent(context, MainActivity::class.java)
            .setAction(Intent.ACTION_VIEW)
            .setData(Uri.parse("splurge://$path"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    )

@Composable
private fun T(text: String, size: TextUnit, color: Int = WColors.TEXT, weight: FontWeight = FontWeight.Normal, maxLines: Int = 1) =
    Text(text, maxLines = maxLines, style = TextStyle(color = c(color), fontSize = size, fontWeight = weight))

@Composable
private fun Label(text: String, color: Int = WColors.FAINT) = T(text.uppercase(), 11.sp, color, FontWeight.Bold)

@Composable
private fun CardBox(context: Context, path: String = "home", padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(26.dp).background(Card).padding(padding).clickable(openApp(context, path)),
        content = content,
    )
}

/** Shown before sign-in or setup is finished. */
@Composable
private fun NotReady(context: Context) {
    CardBox(context) {
        Image(ImageProvider(R.drawable.ic_launcher_foreground), "Splurge", GlanceModifier.size(40.dp))
        Spacer(GlanceModifier.defaultWeight())
        T("Open Splurge to get started", 13.sp, WColors.SUB, maxLines = 2)
    }
}

private fun rupees(p: Long) = Money.format(p, decimals = false)

// =================================================================== 1. Runway

class RunwayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        val dots = WidgetArt.runwayDots(context, d.daysInPeriod, d.todayIndex, over = d.overPaise > 0)
        provideContent {
            if (!d.ready) return@provideContent NotReady(context)
            val over = d.overPaise > 0
            CardBox(context, padding = 14.dp) {
                Label("Today", if (over) WColors.NEGATIVE else WColors.ACCENT)
                Spacer(GlanceModifier.height(4.dp))
                if (!d.hasBudget) {
                    T("Set a budget", 20.sp, weight = FontWeight.Bold)
                    T("to see what's safe to spend", 11.sp, WColors.SUB, maxLines = 2)
                } else {
                    T(if (over) "₹0" else rupees(d.safeTodayPaise), 34.sp, if (over) WColors.NEGATIVE else WColors.TEXT, FontWeight.Bold)
                    T(if (over) "${rupees(d.overPaise)} over this month" else "safe to spend today", 11.sp, WColors.SUB)
                }
                Spacer(GlanceModifier.defaultWeight())
                Image(ImageProvider(dots), "${d.daysLeft} days left this month", GlanceModifier.fillMaxWidth())
            }
        }
    }
}

// =================================================================== 2. Category ring

class CategoryRingWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        val ring = WidgetArt.ring(context, d.categories.map { it.second })
        provideContent {
            if (!d.ready) return@provideContent NotReady(context)
            CardBox(context, padding = 12.dp) {
                Box(GlanceModifier.fillMaxWidth().defaultWeight(), contentAlignment = Alignment.Center) {
                    Image(ImageProvider(ring), "Spending by category", GlanceModifier.size(112.dp))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        T(rupees(d.spentPaise), 18.sp, weight = FontWeight.Bold)
                        T("spent in ${d.monthLabel.take(3)}", 10.sp, WColors.FAINT)
                    }
                }
                Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    d.categories.forEachIndexed { i, _ ->
                        Box(GlanceModifier.size(6.dp).cornerRadius(3.dp).background(c(WColors.forIndex(i)))) {}
                        if (i < d.categories.lastIndex) Spacer(GlanceModifier.width(5.dp))
                    }
                }
            }
        }
    }
}

// =================================================================== 3. Week bars

class WeekBarsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        val bars = WidgetArt.weekBars(context, d.week, d.dailyLimitPaise)
        provideContent {
            if (!d.ready) return@provideContent NotReady(context)
            CardBox(context, padding = 14.dp) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Label("Last 7 days")
                    Spacer(GlanceModifier.defaultWeight())
                    if (d.dailyLimitPaise > 0) T("${rupees(d.dailyLimitPaise)}/day limit", 11.sp, WColors.NEGATIVE)
                }
                T(rupees(d.weekTotalPaise), 22.sp, weight = FontWeight.Bold)
                Spacer(GlanceModifier.defaultWeight())
                Image(ImageProvider(bars), "Spending for each of the last seven days", GlanceModifier.fillMaxWidth())
            }
        }
    }
}

// =================================================================== 4. At a glance

class AtAGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent {
            // No card: just text on the wallpaper, like a clock.
            Row(
                GlanceModifier.fillMaxSize().padding(horizontal = 8.dp).clickable(openApp(context, "home")),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(ImageProvider(R.drawable.ic_launcher_foreground), "Splurge", GlanceModifier.size(36.dp))
                Spacer(GlanceModifier.width(8.dp))
                Column {
                    when {
                        !d.ready -> T("Open Splurge to get started", 16.sp)
                        !d.hasBudget -> {
                            T("${rupees(d.spentPaise)} spent", 20.sp)
                            T("in ${d.monthLabel} · set a budget to see what's left", 12.sp, WColors.SUB)
                        }
                        d.overPaise > 0 -> {
                            T("${rupees(d.overPaise)} over budget", 20.sp, WColors.NEGATIVE)
                            T("${d.daysLeft} days to go in ${d.monthLabel}", 12.sp, WColors.SUB)
                        }
                        else -> {
                            T("${rupees(d.safeTodayPaise)} left today", 20.sp)
                            T("${rupees(d.leftPaise)} for the month · ${d.daysLeft} days to go", 12.sp, WColors.SUB)
                        }
                    }
                }
            }
        }
    }
}

// =================================================================== 5. One-tap repeats

private val KeyAmount = ActionParameters.Key<Long>("amount")
private val KeyMerchant = ActionParameters.Key<String>("merchant")
private val KeyCategory = ActionParameters.Key<String>("category")

/** Logs a repeat straight away, without opening the app. */
class LogRepeatAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val amount = parameters[KeyAmount] ?: return
        val merchant = parameters[KeyMerchant] ?: return
        val category = Category.entries.firstOrNull { it.name == parameters[KeyCategory] } ?: Category.OTHER
        context.container.repo.addExpense(amount, merchant, category, System.currentTimeMillis(), null, null, note = "Logged from widget")
        Handler(Looper.getMainLooper()).post {
            Toast.makeText(context, "Logged ${Money.format(amount)} at $merchant", Toast.LENGTH_SHORT).show()
        }
        SplurgeWidgets.updateAll(context)
    }
}

class RepeatsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent {
            if (!d.ready) return@provideContent NotReady(context)
            CardBox(context, path = "add", padding = 14.dp) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Label("Tap to log again")
                    Spacer(GlanceModifier.defaultWeight())
                    Box(
                        GlanceModifier.size(28.dp).cornerRadius(14.dp).background(c(WColors.ACCENT)).clickable(openApp(context, "add")),
                        contentAlignment = Alignment.Center,
                    ) { T("+", 16.sp, WColors.ACCENT_INK, FontWeight.Bold) }
                }
                Spacer(GlanceModifier.height(10.dp))
                if (d.repeats.isEmpty()) {
                    T("Your usual small payments show up here once you've made them a couple of times.", 12.sp, WColors.SUB, maxLines = 3)
                } else {
                    d.repeats.chunked(2).forEachIndexed { r, pair ->
                        if (r > 0) Spacer(GlanceModifier.height(8.dp))
                        Row(GlanceModifier.fillMaxWidth()) {
                            pair.forEachIndexed { i, rep ->
                                if (i > 0) Spacer(GlanceModifier.width(8.dp))
                                RepeatTile(rep, i + r * 2, GlanceModifier.defaultWeight())
                            }
                            if (pair.size == 1) { Spacer(GlanceModifier.width(8.dp)); Spacer(GlanceModifier.defaultWeight()) }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun RepeatTile(rep: Repeat, index: Int, modifier: GlanceModifier) {
        val tint = WColors.forIndex(index)
        Row(
            modifier.height(46.dp).cornerRadius(16.dp).background(c(WColors.TILE)).padding(horizontal = 10.dp)
                .clickable(actionRunCallback<LogRepeatAction>(actionParametersOf(KeyAmount to rep.amountPaise, KeyMerchant to rep.merchant, KeyCategory to rep.category.name))),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(GlanceModifier.size(8.dp).cornerRadius(4.dp).background(c(tint))) {}
            Spacer(GlanceModifier.width(8.dp))
            Column {
                T(rep.merchant, 12.sp, weight = FontWeight.Bold)
                T(Money.format(rep.amountPaise, decimals = false), 11.sp, WColors.SUB)
            }
        }
    }
}

// =================================================================== 6. Just paid: split it?

class JustPaidWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val d = WidgetData.load(context)
        provideContent {
            if (!d.ready) return@provideContent NotReady(context)
            val t = d.justPaid
            if (t == null) {
                CardBox(context) {
                    Label("Just paid", WColors.POSITIVE)
                    Spacer(GlanceModifier.defaultWeight())
                    T("All caught up", 20.sp, weight = FontWeight.Bold)
                    T("Your next payment shows up here, ready to split.", 12.sp, WColors.SUB, maxLines = 2)
                }
                return@provideContent
            }
            val mins = ((System.currentTimeMillis() - t.timestamp) / 60_000).coerceAtLeast(0)
            val ago = if (mins < 1) "just now" else if (mins < 60) "$mins min ago" else "${mins / 60} h ago"
            CardBox(context, path = "split/${t.id}") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Label("Just paid", WColors.POSITIVE)
                    Spacer(GlanceModifier.width(6.dp))
                    T("· $ago", 11.sp, WColors.FAINT)
                }
                Spacer(GlanceModifier.height(4.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    T(Money.format(t.amountPaise, decimals = false), 26.sp, weight = FontWeight.Bold)
                    Spacer(GlanceModifier.width(8.dp))
                    T(t.merchant, 13.sp, WColors.SUB)
                }
                Spacer(GlanceModifier.defaultWeight())
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (d.splitFriends.isNotEmpty()) {
                        T("Split with", 12.sp, WColors.SUB)
                        Spacer(GlanceModifier.width(8.dp))
                        d.splitFriends.forEachIndexed { i, p ->
                            if (i > 0) Spacer(GlanceModifier.width(4.dp))
                            Box(
                                GlanceModifier.size(30.dp).cornerRadius(15.dp).background(c(WColors.forIndex(i))),
                                contentAlignment = Alignment.Center,
                            ) { T(initialsOf(p.name), 10.sp, 0xFF0B1020.toInt(), FontWeight.Bold) }
                        }
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    Box(
                        GlanceModifier.height(36.dp).cornerRadius(18.dp).background(c(WColors.ACCENT)).padding(horizontal = 16.dp)
                            .clickable(openApp(context, "split/${t.id}")),
                        contentAlignment = Alignment.Center,
                    ) { T("Split", 13.sp, WColors.ACCENT_INK, FontWeight.Bold) }
                }
            }
        }
    }
}

// =================================================================== Receivers and refresh

class RunwayWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = RunwayWidget() }
class CategoryRingWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = CategoryRingWidget() }
class WeekBarsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = WeekBarsWidget() }
class AtAGlanceWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = AtAGlanceWidget() }
class RepeatsWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = RepeatsWidget() }
class JustPaidWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget: GlanceAppWidget = JustPaidWidget() }

object SplurgeWidgets {
    /** Redraws every Splurge widget on the home screen. */
    suspend fun updateAll(context: Context) {
        runCatching { RunwayWidget().updateAll(context) }
        runCatching { CategoryRingWidget().updateAll(context) }
        runCatching { WeekBarsWidget().updateAll(context) }
        runCatching { AtAGlanceWidget().updateAll(context) }
        runCatching { RepeatsWidget().updateAll(context) }
        runCatching { JustPaidWidget().updateAll(context) }
    }
}
