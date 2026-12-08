package com.sparsh.target.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    private val notifPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { vm.refreshPermissions(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        handleIntent(intent)
        setContent { AppTheme { AppRoot(vm) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        vm.refreshPermissions(this)
    }

    private fun handleIntent(i: Intent?) {
        if (i == null) return
        i.getStringExtra(EXTRA_TAB)?.let { name -> Tab.values().firstOrNull { it.name == name }?.let { vm.tab = it } }
        if (i.getBooleanExtra(EXTRA_QUICK_LOG, false)) {
            vm.quickLog = QuickTarget(LocalDate.now().toEpochDay())
            i.removeExtra(EXTRA_QUICK_LOG)
        }
    }

    companion object {
        const val EXTRA_QUICK_LOG = "quick_log"
        const val EXTRA_TAB = "tab"
    }
}

@Composable
private fun AppRoot(vm: MainViewModel) {
    val ui = vm.ui.collectAsStateWithLifecycle().value
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm.message) {
        vm.message?.let { snackbar.showSnackbar(it); vm.message = null }
    }

    Scaffold(
        containerColor = Canvas,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar(containerColor = CardWhite, tonalElevation = 0.dp) {
                Tab.values().forEach { t ->
                    val badge = if (t == Tab.INBOX && ui != null && ui.snap.pending.isNotEmpty()) " (${ui.snap.pending.size})" else ""
                    NavigationBarItem(
                        selected = vm.tab == t,
                        onClick = { vm.tab = t },
                        icon = {},
                        alwaysShowLabel = true,
                        label = { Text(t.label + badge, fontSize = 11.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedTextColor = Ink, unselectedTextColor = Slate, indicatorColor = Border,
                        ),
                    )
                }
            }
        },
    ) { pad ->
        if (ui == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LockBanner(ui.dash.unclosedDays) { vm.closingDay = it }
            CommandDashboard(ui.dash)
            Spacer(Modifier.height(2.dp))
            when (vm.tab) {
                Tab.TODAY -> TodayScreen(ui, vm)
                Tab.LEDGER -> LedgerScreen(ui, vm)
                Tab.INBOX -> InboxScreen(ui, vm)
                Tab.LEAKS -> LeaksScreen(ui)
                Tab.SETTINGS -> SettingsScreen(ui, vm)
            }
        }

        val heads = ui.snap.heads
        vm.quickLog?.let { target ->
            QuickEntrySheet(
                heads = heads,
                target = target,
                onSave = { type, paise, headId, note -> vm.saveEntry(target, type, paise, headId, note) },
                onDelete = if (target.editing != null) ({ id -> vm.deleteEntry(id) }) else null,
                onDismiss = { vm.quickLog = null },
            )
        }
        vm.closingDay?.let { day ->
            DayCloseSheet(
                day = day,
                entries = ui.snap.entries.filter { it.dayEpoch == day },
                headNames = heads.associate { it.id to it.name },
                pendingCount = ui.snap.pending.count { it.dayEpoch == day },
                closed = day in ui.snap.closedDays,
                onAdd = { vm.quickLog = QuickTarget(day) },
                onGoInbox = { vm.tab = Tab.INBOX; vm.closingDay = null },
                onZero = { vm.closeDay(day, true) },
                onClose = { vm.closeDay(day, false) },
                onEdit = { vm.quickLog = QuickTarget(day, it) },
                onDismiss = { vm.closingDay = null },
            )
        }
    }
}
