package com.sparsh.target.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.sparsh.target.TargetApp
import com.sparsh.target.domain.Dashboard
import com.sparsh.target.domain.Metrics
import com.sparsh.target.domain.Money
import com.sparsh.target.ui.MainActivity

private val Canvas = Color(0xFFF8FAFC)
private val Ink = Color(0xFF0F172A)
private val Slate = Color(0xFF475569)
private val Emerald = Color(0xFF10B981)
private val Coral = Color(0xFFEF4444)

class TargetWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repo = (context.applicationContext as TargetApp).repo
        val d = Metrics.dashboard(repo.snapshot())
        provideContent { Content(d) }
    }

    @androidx.compose.runtime.Composable
    private fun Content(d: Dashboard) {
        val todayColor = if (d.todayNetPaise >= 0) Emerald else Coral
        val quickLog = actionStartActivity<MainActivity>(
            actionParametersOf(ActionParameters.Key<Boolean>(MainActivity.EXTRA_QUICK_LOG) to true),
        )
        Column(
            modifier = GlanceModifier.fillMaxSize().background(Canvas).cornerRadius(16.dp).padding(12.dp)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            Row(modifier = GlanceModifier.fillMaxWidth()) {
                Stat("DAYS LEFT", "${d.daysLeft}", Ink, GlanceModifier.defaultWeight())
                Stat("REACHED", Money.pct(d.percent), if (d.percent >= 0) Emerald else Coral, GlanceModifier.defaultWeight())
                Stat("TODAY'S NET", Money.signed(d.todayNetPaise), todayColor, GlanceModifier.defaultWeight())
            }
            Spacer(GlanceModifier.height(10.dp))
            Box(
                modifier = GlanceModifier.fillMaxWidth().height(44.dp).background(Ink).cornerRadius(10.dp)
                    .clickable(quickLog),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    "+ Quick Log",
                    style = TextStyle(
                        color = ColorProvider(Color.White),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Stat(label: String, value: String, color: Color, modifier: GlanceModifier) {
        Column(modifier = modifier) {
            Text(label, style = TextStyle(color = ColorProvider(Slate), fontSize = 10.sp, fontWeight = FontWeight.Medium))
            Text(value, style = TextStyle(color = ColorProvider(color), fontSize = 18.sp, fontWeight = FontWeight.Bold))
        }
    }
}

class TargetWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TargetWidget()
}
