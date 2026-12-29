package dev.remotegpt.app

import android.graphics.Bitmap
import android.icu.text.MeasureFormat
import android.icu.util.Measure
import android.icu.util.MeasureUnit
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.unit.dp
import dev.remotegpt.app.ui.connectionLabel
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dev.remotegpt.app.ui.HostDetailsScreen
import dev.remotegpt.app.ui.WorkbenchTheme
import dev.remotegpt.client.AccountRateLimits
import dev.remotegpt.client.HostProfile
import dev.remotegpt.client.RateLimitWindow
import dev.remotegpt.client.SshEndpoint
import java.io.File
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HostDetailsDeviceTest {
    @get:Rule val compose = createComposeRule()

    @Test fun remoteEnvironmentShowsLoadingUnavailableAndAccountWindows() {
        val development = HostProfile(name = "Development", endpoint = SshEndpoint(host = "dev.example", username = "dev"))
        val staging = HostProfile(name = "Staging", endpoint = SshEndpoint(host = "staging.example", username = "dev"))
        var profile by mutableStateOf(development)
        var workspaces by mutableStateOf(mapOf(development.id to HostWorkspace(connection = ConnectionStatus.ONLINE),
            staging.id to HostWorkspace(connection = ConnectionStatus.ONLINE,
                accountRateLimits = AccountRateLimits(RateLimitWindow(80, null, null), null))))
        val opened = mutableListOf<String>()
        fun updateDevelopment(change: (HostWorkspace) -> HostWorkspace) {
            workspaces = workspaces + (development.id to change(workspaces.getValue(development.id)))
        }
        compose.setContent { WorkbenchTheme {
            HostDetailsScreen(profile, workspaces.getValue(profile.id), {}, {}, {}, {}, onOpenEnvironment = {
                opened += profile.id
                if (profile.id == development.id) updateDevelopment { it.copy(loadingAccountRateLimits = true) }
            })
        } }
        compose.onNodeWithText(tr(R.string.ui_remote_environment)).performClick()
        compose.onNodeWithText(tr(R.string.ui_loading_usage_limits)).assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(listOf(development.id), opened)
            updateDevelopment { it.copy(loadingAccountRateLimits = false) }
        }
        compose.onNodeWithText(tr(R.string.ui_unavailable)).assertIsDisplayed()
        val primaryReset = 1790000000L
        val secondaryReset = 1790500000L
        compose.runOnIdle {
            updateDevelopment { it.copy(accountRateLimits = AccountRateLimits(
                RateLimitWindow(25, 300, primaryReset), RateLimitWindow(0, null, secondaryReset))) }
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val locale = context.resources.configuration.locales[0] ?: Locale.getDefault()
        val percentage = NumberFormat.getPercentInstance(locale)
        fun usage(used: Double) = tr(R.string.ui_usage_window_percentages,
            percentage.format(used), percentage.format(1.0 - used))
        val date = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale)
        val fiveHours = MeasureFormat.getInstance(locale, MeasureFormat.FormatWidth.WIDE).format(Measure(5, MeasureUnit.HOUR))
        compose.onNodeWithText(tr(R.string.ui_usage_window_duration, fiveHours)).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_secondary_usage_window)).assertIsDisplayed()
        compose.onNodeWithText(usage(.25)).assertIsDisplayed()
        compose.onNodeWithText(usage(0.0)).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_usage_window_reset, date.format(Date(primaryReset * 1000)))).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_usage_window_reset, date.format(Date(secondaryReset * 1000)))).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_unavailable)).assertDoesNotExist()
        if (InstrumentationRegistry.getArguments().getString("captureScreenshot") == "true") {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val screenshot = instrumentation.uiAutomation.takeScreenshot()
            try {
                File(instrumentation.targetContext.filesDir, "codex-usage-limits.png").outputStream().use {
                    screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            } finally {
                screenshot.recycle()
            }
        }

        compose.runOnIdle { profile = staging }
        compose.onNodeWithText(tr(R.string.ui_codex_usage_limits)).assertDoesNotExist()
        compose.onNodeWithText(tr(R.string.ui_remote_environment)).performClick()
        compose.onNodeWithText(usage(.8)).assertIsDisplayed()
        compose.onNodeWithText(usage(.25)).assertDoesNotExist()
        compose.onNodeWithText(tr(R.string.ui_usage_window_reset, tr(R.string.ui_unavailable))).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_secondary_usage_window)).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_unavailable)).assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(development.id, staging.id), opened) }
    }

    @Test fun connectionActionsStayInSettingsAndFollowTheConnectionState() {
        var workspace by mutableStateOf(HostWorkspace())
        var connections = 0
        var disconnections = 0
        var edits = 0
        val profile = HostProfile(name = "Development", endpoint = SshEndpoint(host = "dev.example", username = "dev"))
        compose.setContent { WorkbenchTheme {
            HostDetailsScreen(profile, workspace, {}, { edits++ },
                onConnect = { connections++; workspace = workspace.copy(connection = ConnectionStatus.CONNECTING) },
                onDisconnect = { disconnections++; workspace = workspace.copy(connection = ConnectionStatus.OFFLINE) })
        } }
        compose.onNodeWithText(tr(R.string.ui_connect)).assertDoesNotExist()
        compose.onNodeWithText(tr(R.string.ui_connection_overview)).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_authentication)).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_jump_hosts)).assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_remote_codex)).assertIsDisplayed()
        compose.onNodeWithContentDescription(tr(R.string.ui_connect)).assertWidthIsAtLeast(48.dp).assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, connectionLabel(ConnectionStatus.OFFLINE))).performClick()
        compose.onNodeWithContentDescription(tr(R.string.ui_cancel_connection)).assertIsDisplayed().performClick()
        assertEquals(1, connections)
        assertEquals(1, disconnections)
        compose.onNodeWithContentDescription(tr(R.string.ui_connect)).assertIsDisplayed()

        compose.runOnIdle { workspace = workspace.copy(connection = ConnectionStatus.ONLINE, serverVersion = "0.165.0") }
        compose.onNodeWithText(tr(R.string.ui_open_projects)).assertDoesNotExist()
        compose.onAllNodesWithContentDescription(tr(R.string.ui_disconnect)).assertCountEquals(1)
        compose.onNodeWithContentDescription(tr(R.string.ui_disconnect))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, connectionLabel(ConnectionStatus.ONLINE)))
        compose.onNodeWithText(tr(R.string.ui_remote_environment)).performClick()
        compose.onNodeWithText(tr(R.string.ui_app_server) + " · 0.165.0").assertIsDisplayed()
        compose.onNodeWithText(tr(R.string.ui_close)).performClick()
        compose.onNodeWithText(tr(R.string.ui_connection_overview)).performClick()
        assertEquals(1, edits)
        assertEquals(ConnectionStatus.ONLINE, workspace.connection)
        compose.onNodeWithContentDescription(tr(R.string.ui_disconnect)).performClick()
        compose.onNodeWithText(tr(R.string.ui_remote_environment)).assertDoesNotExist()
        assertEquals(2, disconnections)

        compose.runOnIdle { workspace = workspace.copy(connection = ConnectionStatus.WAITING_NETWORK) }
        compose.onNodeWithContentDescription(tr(R.string.ui_stop_reconnecting)).performClick()
        assertEquals(ConnectionStatus.OFFLINE, workspace.connection)
        assertEquals(3, disconnections)

        compose.runOnIdle { workspace = workspace.copy(connection = ConnectionStatus.ERROR, needsBootstrap = true) }
        compose.onNodeWithContentDescription(tr(R.string.ui_set_up_and_connect)).performClick()
        assertEquals(2, connections)
        compose.onNodeWithContentDescription(tr(R.string.ui_cancel_connection)).assertIsDisplayed()
    }
}
