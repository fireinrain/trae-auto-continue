package com.sunrise.trae.autocontinue

import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.components.PersistentStateComponent
import com.intellij.openapi.components.State
import com.intellij.openapi.components.Storage

@State(
    name = "com.sunrise.trae.autocontinue.AutoContinueSettings",
    storages = [Storage("TraeAutoContinueSettings.xml")]
)
class AutoContinueSettings : PersistentStateComponent<AutoContinueSettings.State> {

    data class State(
        var enabled: Boolean = true,
        var pollIntervalMs: Int = 1000,
        var clickCooldownMs: Int = 3000,
        var buttonTexts: MutableList<String> = mutableListOf("Continue", "继续", "Resume", "继续生成", "继续执行"),
        // Safety: require the button text to match exactly (after stripping icons/hotkey hints)
        // instead of a substring match, to avoid clicking "Discontinued"/"Continue with ...".
        var exactMatchOnly: Boolean = true,
        var debugLog: Boolean = false,
        // Safety: only click when the component's class/name looks related to chat/ai/agent (best-effort). 
        // When false, clicks any matching button text anywhere in IDE (riskier).
        var requireContextHint: Boolean = false,
        var contextHints: MutableList<String> = mutableListOf("trae", "chat", "agent", "icube", "assistant", "ai")
    )

    private var state = State()

    override fun getState(): State = state

    override fun loadState(state: State) {
        this.state = state
        // Ensure defaults exist if config was previously saved with empty lists.
        if (this.state.buttonTexts.isEmpty()) {
            this.state.buttonTexts = State().buttonTexts
        }
        if (this.state.contextHints.isEmpty()) {
            this.state.contextHints = State().contextHints
        }
    }

    companion object {
        fun getInstance(): AutoContinueSettings {
            return ApplicationManager.getApplication().getService(AutoContinueSettings::class.java)
        }
    }
}