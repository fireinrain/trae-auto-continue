package com.sunrise.trae.autocontinue

import com.intellij.notification.NotificationType
import com.intellij.openapi.actionSystem.AnAction
import com.intellij.openapi.actionSystem.AnActionEvent

class ToggleAutoContinueAction : AnAction() {

    override fun actionPerformed(e: AnActionEvent) {
        val settings = AutoContinueSettings.getInstance()
        val next = !settings.state.enabled
        settings.state.enabled = next

        val service = AutoContinueService.getInstance()
        if (next) {
            service.start()
            service.notify(I18n.t("Trae Auto Continue: ON", "Trae 自动继续：已开启"), NotificationType.INFORMATION)
        } else {
            service.stop()
            service.notify(I18n.t("Trae Auto Continue: OFF", "Trae 自动继续：已关闭"), NotificationType.INFORMATION)
        }
    }

    override fun update(e: AnActionEvent) {
        val enabled = AutoContinueSettings.getInstance().state.enabled
        e.presentation.text = if (enabled) {
            I18n.t("Trae Auto Continue: Disable", "Trae 自动继续：禁用")
        } else {
            I18n.t("Trae Auto Continue: Enable", "Trae 自动继续：启用")
        }
        e.presentation.description = I18n.t(
            "Toggle automatic clicking of Continue/继续 buttons in Trae AI chat",
            "切换 Trae AI 对话中 Continue/继续 按钮的自动点击"
        )
    }
}
