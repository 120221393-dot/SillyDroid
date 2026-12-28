package com.jm.sillydroid.feature.settings.ui.about

import android.content.Intent
import android.net.Uri
import android.widget.ImageButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.jm.sillydroid.domain.settings.HostPreferencesRepository

/**
 * 管理设置页关于区的外部入口、问题反馈与崩溃日志开关。
 *
 * 允许：构造外部浏览器 Intent 并委托 Activity 发起；不允许绕过宿主统一的外部流程抑制策略。
 */
class BootstrapSettingsAboutController(
    private val activity: AppCompatActivity,
    private val githubButton: ImageButton,
    private val feedbackButtons: List<MaterialButton> = emptyList(),
    private val crashUploadSwitch: MaterialSwitch,
    private val hostPreferencesRepository: HostPreferencesRepository,
    private val githubRepository: String,
    private val externalBrowserFailureMessage: () -> String,
    private val launchExternalIntent: (Intent) -> Boolean
) {
    /** 初始化关于区按钮与开关，保持宿主设置真值单向写入。 */
    fun initialize() {
        githubButton.setOnClickListener {
            openProjectHomePage()
        }
        feedbackButtons.forEach { button ->
            button.setOnClickListener {
                openProjectIssuesPage()
            }
        }
        crashUploadSwitch.isChecked = hostPreferencesRepository.crashLogUploadEnabled
        crashUploadSwitch.setOnCheckedChangeListener { _, isChecked ->
            hostPreferencesRepository.crashLogUploadEnabled = isChecked
        }
    }

    /** 打开项目主页；实际 startActivity 由设置页统一包裹悬浮浏览器抑制令牌。 */
    private fun openProjectHomePage() {
        val repository = githubRepository.trim()
        openExternalUrl("https://github.com/$repository")
    }

    /** 打开项目 GitHub Issues 页面用于帮助与报错反馈。 */
    fun openProjectIssuesPage() {
        val repository = githubRepository.trim()
        openExternalUrl("https://github.com/$repository/issues")
    }

    private fun openExternalUrl(url: String) {
        val launched = launchExternalIntent(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addCategory(Intent.CATEGORY_BROWSABLE)
            }
        )
        if (!launched) {
            Toast.makeText(activity, externalBrowserFailureMessage(), Toast.LENGTH_SHORT).show()
        }
    }
}
