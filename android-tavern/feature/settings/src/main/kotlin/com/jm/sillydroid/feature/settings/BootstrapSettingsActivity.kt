package com.jm.sillydroid.feature.settings

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.Settings
import android.view.MenuItem
import android.view.View
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.addCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.widget.doAfterTextChanged
import androidx.core.widget.NestedScrollView
import androidx.lifecycle.ViewModelProvider
import com.google.android.material.R as MaterialR
import com.google.android.material.appbar.MaterialToolbar
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.DynamicColors
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.google.android.material.tabs.TabLayout
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.jm.sillydroid.core.ui.window.SystemBarAppearanceController
import com.jm.sillydroid.core.model.bootstrap.shouldPreferTavernServerLog
import com.jm.sillydroid.core.model.settings.HostDisplayMode
import com.jm.sillydroid.core.ui.scroll.DraggableScrollThumbController
import com.jm.sillydroid.core.model.settings.SettingsNavigationContract
import com.jm.sillydroid.domain.app.SillyDroidAppGraph
import com.jm.sillydroid.domain.app.SillyDroidAppGraphProvider
import com.jm.sillydroid.domain.app.HostFloatingBrowserController
import com.jm.sillydroid.domain.app.HostFloatingBrowserControllerProvider
import com.jm.sillydroid.domain.bootstrap.BootstrapController
import com.jm.sillydroid.feature.settings.model.SettingsActivityUiState
import com.jm.sillydroid.feature.settings.model.SettingsTab
import com.jm.sillydroid.feature.settings.ui.about.BootstrapSettingsAboutController
import com.jm.sillydroid.feature.settings.ui.data.BootstrapSettingsDataCoordinator
import com.jm.sillydroid.feature.settings.ui.extensions.BootstrapSettingsExtensionsCoordinator
import com.jm.sillydroid.feature.settings.ui.form.BootstrapSettingsFormController
import com.jm.sillydroid.feature.settings.ui.guide.SettingsGuideCarouselDialogController
import com.jm.sillydroid.feature.settings.ui.guide.SettingsGuidePage
import com.jm.sillydroid.feature.settings.ui.logs.BootstrapSettingsLogsCoordinator
import com.jm.sillydroid.feature.settings.ui.screen.BootstrapSettingsScreenController
import com.jm.sillydroid.feature.settings.ui.screen.RuntimePatchBottomSheetController
import com.jm.sillydroid.feature.settings.ui.screen.SettingsActivityStateController
import com.jm.sillydroid.feature.settings.ui.settings.BootstrapSettingsSettingsCoordinator
import com.jm.sillydroid.feature.settings.ui.settings.BootstrapSettingsQuickActionsController
import com.jm.sillydroid.feature.settings.ui.terminal.HostConsoleSessionStoreRegistry
import com.jm.sillydroid.feature.settings.ui.terminal.TerminalExtraKeysStripView
import com.jm.sillydroid.feature.settings.ui.terminal.TerminalPageController
import com.jm.sillydroid.feature.settings.ui.terminal.TermuxHostConsoleSessionFactory
import com.jm.sillydroid.feature.settings.viewmodel.SettingsActivityViewModel
import com.jm.sillydroid.feature.settings.viewmodel.SettingsActivityViewModelFactory
import com.termux.view.TerminalView
import com.jm.sillydroid.ui.update.AppUpdateCoordinator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.CRC32
import kotlinx.coroutines.launch

/**
 * 宿主设置页，管理运行时配置、数据导入导出、日志、扩展、终端和关于信息。
 *
 * 允许：通过 domain/app 契约协调进程级能力；不允许直接依赖主界面 Activity 或创建浏览器窗口。
 */
class BootstrapSettingsActivity : AppCompatActivity() {
    companion object {
        private const val resultShouldStartKey = SettingsNavigationContract.resultShouldStartKey
        private const val resultShouldReloadTavernUiKey = SettingsNavigationContract.resultShouldReloadTavernUiKey
        private const val resultShouldForceFreshWebViewLoadKey = SettingsNavigationContract.resultShouldForceFreshWebViewLoadKey
        private const val resultShouldRecreateMainActivityKey = SettingsNavigationContract.resultShouldRecreateMainActivityKey
        private const val resultBrowserDataClearMaskKey = SettingsNavigationContract.resultBrowserDataClearMaskKey
        private const val openExtensionsTabKey = SettingsNavigationContract.openExtensionsTabKey
        private const val openDefaultExtensionsInstallerKey = SettingsNavigationContract.openDefaultExtensionsInstallerKey
        private const val tavernDocumentsRootDocumentId = "root"
        private const val mtManagerPackageName = "bin.mt.plus"
        private const val mtManagerMainActivityName = "bin.mt.plus.Main"
        private const val mtManagerShortcutActivityName = "bin.mt.plus.ShortcutActivity"
        private const val mtManagerShortcutAction = "bin.mt.plus.ACTION_SHORTCUT"
        private const val mtManagerShortcutOperationGoto = "goto"
        private const val guidePreferencesName = "bootstrap-settings-guides"
        private const val mtManagerGuideShownKey = "mt-manager-guide-shown"

        fun createIntent(
            activity: Activity,
            openExtensionsTab: Boolean = false,
            openDefaultExtensionsInstaller: Boolean = false
        ): Intent {
            return Intent(activity, BootstrapSettingsActivity::class.java)
                .putExtra(openExtensionsTabKey, openExtensionsTab)
                .putExtra(openDefaultExtensionsInstallerKey, openDefaultExtensionsInstaller)
        }

        fun shouldStartBootstrap(data: Intent?): Boolean {
            return data?.getBooleanExtra(resultShouldStartKey, false) == true
        }

        fun shouldReloadTavernUi(data: Intent?): Boolean {
            return data?.getBooleanExtra(resultShouldReloadTavernUiKey, false) == true
        }

        fun shouldForceFreshWebViewLoad(data: Intent?): Boolean {
            return data?.getBooleanExtra(resultShouldForceFreshWebViewLoadKey, false) == true
        }

        fun shouldRecreateMainActivity(data: Intent?): Boolean {
            return data?.getBooleanExtra(resultShouldRecreateMainActivityKey, false) == true
        }

        fun browserDataClearMask(data: Intent?): Int {
            return data?.getIntExtra(resultBrowserDataClearMaskKey, 0) ?: 0
        }
    }

    private lateinit var toolbar: MaterialToolbar
    private lateinit var toolbarTitleView: TextView
    private lateinit var toolbarAboutEntryView: TextView
    private lateinit var tabLayout: TabLayout
    private lateinit var rootView: View
    private lateinit var topShellView: View
    private lateinit var scrollView: NestedScrollView
    private lateinit var loadingIndicator: LinearProgressIndicator
    private lateinit var searchLayout: TextInputLayout
    private lateinit var searchInput: TextInputEditText
    private lateinit var quickActionsButton: MaterialButton
    private lateinit var dataPanelView: View
    private lateinit var quickFieldContainer: LinearLayout
    private lateinit var floatingBrowserSwitch: MaterialSwitch
    private lateinit var floatingLogsSwitch: MaterialSwitch
    private lateinit var backgroundOnlyModeSwitch: MaterialSwitch
    private lateinit var backgroundHealthCheckSwitch: MaterialSwitch
    private lateinit var launchModeRow: View
    private lateinit var launchModeValueView: TextView
    private lateinit var tavernRuntimePatchRow: View
    private lateinit var tavernRuntimePatchConfigureButton: MaterialButton
    private lateinit var tavernRuntimePatchSwitch: MaterialSwitch
    private lateinit var pullRefreshSwitch: MaterialSwitch
    private lateinit var browserEngineRow: View
    private lateinit var browserEngineValueView: TextView
    private lateinit var nodeMemoryLimitRow: View
    private lateinit var nodeMemoryLimitValueView: TextView
    private lateinit var nodeNewSpaceLimitRow: View
    private lateinit var nodeNewSpaceLimitValueView: TextView
    private lateinit var displayModeRow: View
    private lateinit var displayModeValueView: TextView
    private lateinit var debugDiagnosticsSwitch: MaterialSwitch
    private lateinit var unrestrictedFileImportSelectionSwitch: MaterialSwitch
    private lateinit var extensionsPanelView: View
    private lateinit var extensionsPageTabs: TabLayout
    private lateinit var extensionsListContainer: LinearLayout
    private lateinit var extensionsEmptyView: TextView
    private lateinit var extensionsInstallButton: ImageButton
    private lateinit var extensionsBatchDeleteButton: ImageButton
    private lateinit var extensionsReloadButton: ImageButton
    private lateinit var extensionsProgressIndicator: LinearProgressIndicator
    private lateinit var extensionsProgressLabel: TextView
    private lateinit var logsPanelView: View
    private lateinit var logsScrollView: NestedScrollView
    private lateinit var logsScrollToBottomButton: android.widget.ImageButton
    private lateinit var logsScrollbarThumb: View
    private lateinit var logsMetaView: TextView
    private lateinit var logsEmptyView: TextView
    private lateinit var logsContentView: TextView
    private lateinit var logsSelectButton: MaterialButton
    private lateinit var logsExportButton: MaterialButton
    private lateinit var logsUploadButton: MaterialButton
    private lateinit var logsReloadButton: MaterialButton
    private lateinit var logsClearButton: MaterialButton
    private lateinit var terminalPanelView: View
    private lateinit var terminalView: TerminalView
    private lateinit var terminalStatusView: TextView
    private lateinit var terminalRetryButton: MaterialButton
    private lateinit var terminalCtrlCButton: MaterialButton
    private lateinit var terminalClearButton: MaterialButton
    private lateinit var terminalResetButton: MaterialButton
    private lateinit var terminalSettingsButton: MaterialButton
    private lateinit var terminalExtraKeysStripView: TerminalExtraKeysStripView
    private lateinit var settingsPanelView: View
    private lateinit var aboutPanelView: View
    private lateinit var bottomActionBarView: View
    private lateinit var aboutGithubButton: ImageButton
    private lateinit var aboutVersionView: TextView
    private lateinit var aboutUpdateStatusView: TextView
    private lateinit var aboutUpdateButton: MaterialButton
    private lateinit var aboutReinstallButton: MaterialButton
    private lateinit var aboutFeedbackButton: MaterialButton
    private lateinit var aboutCrashUploadSwitch: MaterialSwitch
    private lateinit var hostPanelView: View
    private lateinit var hostBatteryButton: MaterialButton
    private lateinit var hostVersionView: TextView
    private lateinit var hostUpdateStatusView: TextView
    private lateinit var hostUpdateButton: MaterialButton
    private lateinit var hostReinstallButton: MaterialButton
    private lateinit var hostFeedbackButton: MaterialButton
    private lateinit var hostUpdateCoordinator: AppUpdateCoordinator
    private lateinit var hostServerPluginsSwitch: MaterialSwitch
    private lateinit var hostSaveButton: MaterialButton
    private lateinit var sectionContainer: LinearLayout
    private lateinit var configPathView: TextView
    private lateinit var warningView: TextView
    private lateinit var restoreDefaultsButton: ImageButton
    private lateinit var importButton: MaterialButton
    private lateinit var exportButton: MaterialButton
    private lateinit var openTavernDirectoryMtButton: MaterialButton
    private lateinit var clearDataButton: MaterialButton
    private lateinit var clearBrowserDataButton: MaterialButton
    private lateinit var saveStartButton: MaterialButton

    private val appGraph: SillyDroidAppGraph
        get() = (application as SillyDroidAppGraphProvider).sillyDroidAppGraph
    private val configRepository by lazy { appGraph.tavernConfigRepository() }
    private val archiveManager by lazy { appGraph.tavernDataArchiveManager() }
    private val hostConfigStore by lazy { appGraph.hostConfigStore }
    private val hostLogRepository by lazy { appGraph.hostLogRepository }
    private val processManager by lazy<BootstrapController> { appGraph.bootstrapController }
    private val runtimeConfigRepository by lazy { appGraph.runtimeConfigRepository }
    private val floatingBrowserController: HostFloatingBrowserController?
        get() = (application as? HostFloatingBrowserControllerProvider)?.hostFloatingBrowserController
    private val settingsActivityViewModel by lazy {
        ViewModelProvider(
            this,
            SettingsActivityViewModelFactory(
                hostPreferencesRepository = hostConfigStore,
                runtimeMetadataRepository = appGraph.runtimeMetadataRepository
            )
        )[SettingsActivityViewModel::class.java]
    }
    private lateinit var screenController: BootstrapSettingsScreenController
    private lateinit var stateController: SettingsActivityStateController
    private lateinit var runtimePatchBottomSheetController: RuntimePatchBottomSheetController
    private lateinit var mtManagerGuideDialogController: SettingsGuideCarouselDialogController
    private lateinit var aboutController: BootstrapSettingsAboutController
    private lateinit var formController: BootstrapSettingsFormController
    private lateinit var settingsCoordinator: BootstrapSettingsSettingsCoordinator
    private lateinit var quickActionsController: BootstrapSettingsQuickActionsController
    private lateinit var dataCoordinator: BootstrapSettingsDataCoordinator
    private lateinit var extensionsCoordinator: BootstrapSettingsExtensionsCoordinator
    private lateinit var logsCoordinator: BootstrapSettingsLogsCoordinator
    private lateinit var terminalPageController: TerminalPageController
    private lateinit var appUpdateCoordinator: AppUpdateCoordinator
    private var floatingBrowserPermissionRequestPending = false
    private var externalFlowFloatingBrowserSuppression: AutoCloseable? = null
    private val consoleSessionStore by lazy {
        HostConsoleSessionStoreRegistry.getOrCreate(
            consoleRuntimeRepository = appGraph.consoleRuntimeRepository,
            sessionFactory = TermuxHostConsoleSessionFactory(applicationContext),
            dispatchers = appGraph.dispatchers
        )
    }

    private val exportArchiveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { targetUri ->
        releaseExternalFlowFloatingBrowserSuppression()
        if (targetUri != null) {
            dataCoordinator.exportArchive(targetUri)
        }
    }

    private val importArchiveLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { sourceUri ->
        releaseExternalFlowFloatingBrowserSuppression()
        if (sourceUri != null) {
            dataCoordinator.inspectArchive(sourceUri) { preview ->
                screenController.confirmImport(preview) {
                    dataCoordinator.importArchive(sourceUri, preview)
                }
            }
        }
    }

    private val floatingBrowserPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        // 系统悬浮窗设置页通常不返回可靠 resultCode，必须回读 Settings.canDrawOverlays 作为唯一真值。
        releaseExternalFlowFloatingBrowserSuppression()
        floatingBrowserPermissionRequestPending = false
        applyFloatingBrowserPermissionResult(showDeniedMessage = true)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        DynamicColors.applyToActivityIfAvailable(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_bootstrap_settings)
        // 设置页顶部本来就是 Material surface；这里直接让系统栏跟 surface 颜色对齐，
        // 避免浅色主题下出现白底白字，也避免顶部留一条和页面断开的系统底色。
        applySettingsSurfaceSystemBars()
        bindViews()
        initializeControllers()
        stateController.initialize()
        abo