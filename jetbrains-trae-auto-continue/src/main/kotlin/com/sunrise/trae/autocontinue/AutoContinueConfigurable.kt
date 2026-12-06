package com.sunrise.trae.autocontinue

import com.intellij.openapi.options.Configurable
import com.intellij.ui.components.JBCheckBox
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBTextField
import com.intellij.util.ui.FormBuilder
import java.awt.BorderLayout
import javax.swing.JComponent
import javax.swing.JPanel

class AutoContinueConfigurable : Configurable {

    private var panel: JPanel? = null
    private val enabledCheckBox = JBCheckBox(I18n.t("Enable Trae Auto Continue", "启用 Trae 自动继续"))
    private val pollIntervalField = JBTextField()
    private val cooldownField = JBTextField()
    private val buttonTextsField = JBTextField()
    private val exactMatchCheckBox = JBCheckBox(
        I18n.t(
            "Only click when the button text matches exactly (safer)",
            "仅当按钮文本精确匹配时点击（更安全）"
        )
    )
    private val requireContextHintCheckBox = JBCheckBox(
        I18n.t(
            "Only click when UI context looks like Trae/AI chat (safer, may miss)",
            "仅在 UI 上下文看起来像 Trae/AI 聊天时点击（更安全，可能漏点）"
        )
    )
    private val contextHintsField = JBTextField()
    private val debugLogCheckBox = JBCheckBox(I18n.t("Enable debug logging", "启用调试日志"))

    override fun getDisplayName(): String = I18n.t("Trae Auto Continue", "Trae 自动继续")

    override fun createComponent(): JComponent {
        val form = FormBuilder.createFormBuilder()
            .addComponent(enabledCheckBox)
            .addLabeledComponent(JBLabel(I18n.t("Poll interval (ms):", "轮询间隔（毫秒）：")), pollIntervalField, 1, false)
            .addLabeledComponent(JBLabel(I18n.t("Click cooldown (ms):", "点击冷却（毫秒）：")), cooldownField, 1, false)
            .addLabeledComponent(JBLabel(I18n.t("Button texts (comma-separated):", "按钮文本（逗号分隔）：")), buttonTextsField, 1, false)
            .addComponent(exactMatchCheckBox)
            .addComponent(requireContextHintCheckBox)
            .addLabeledComponent(JBLabel(I18n.t("Context hints (comma-separated):", "上下文关键字（逗号分隔）：")), contextHintsField, 1, false)
            .addComponent(debugLogCheckBox)
            .addComponentFillVertically(JPanel(), 0)
            .panel

        val wrapper = JPanel(BorderLayout())
        wrapper.add(form, BorderLayout.NORTH)
        panel = wrapper
        reset()
        return wrapper
    }

    override fun isModified(): Boolean {
        val s = AutoContinueSettings.getInstance().state
        return enabledCheckBox.isSelected != s.enabled ||
                pollIntervalField.text.trim() != s.pollIntervalMs.toString() ||
                cooldownField.text.trim() != s.clickCooldownMs.toString() ||
                buttonTextsField.text.trim() != s.buttonTexts.joinToString(", ") ||
                exactMatchCheckBox.isSelected != s.exactMatchOnly ||
                requireContextHintCheckBox.isSelected != s.requireContextHint ||
                contextHintsField.text.trim() != s.contextHints.joinToString(", ") ||
                debugLogCheckBox.isSelected != s.debugLog
    }

    override fun apply() {
        val s = AutoContinueSettings.getInstance().state
        s.enabled = enabledCheckBox.isSelected
        s.pollIntervalMs = pollIntervalField.text.trim().toIntOrNull()?.coerceAtLeast(300) ?: 1000
        s.clickCooldownMs = cooldownField.text.trim().toIntOrNull()?.coerceAtLeast(0) ?: 3000
        s.buttonTexts = splitCsv(buttonTextsField.text).ifEmpty { mutableListOf("Continue", "继续", "Resume", "继续生成", "继续执行") }
        s.exactMatchOnly = exactMatchCheckBox.isSelected
        s.requireContextHint = requireContextHintCheckBox.isSelected
        s.contextHints = splitCsv(contextHintsField.text).ifEmpty { mutableListOf("trae", "chat", "agent", "icube", "assistant", "ai") }
        s.debugLog = debugLogCheckBox.isSelected

        val service = AutoContinueService.getInstance()
        if (s.enabled) {
            service.restart()
        } else {
            service.stop()
        }
    }

    override fun reset() {
        val s = AutoContinueSettings.getInstance().state
        enabledCheckBox.isSelected = s.enabled
        pollIntervalField.text = s.pollIntervalMs.toString()
        cooldownField.text = s.clickCooldownMs.toString()
        buttonTextsField.text = s.buttonTexts.joinToString(", ")
        exactMatchCheckBox.isSelected = s.exactMatchOnly
        requireContextHintCheckBox.isSelected = s.requireContextHint
        contextHintsField.text = s.contextHints.joinToString(", ")
        debugLogCheckBox.isSelected = s.debugLog
    }

    private fun splitCsv(value: String): MutableList<String> {
        return value.split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toMutableList()
    }
}