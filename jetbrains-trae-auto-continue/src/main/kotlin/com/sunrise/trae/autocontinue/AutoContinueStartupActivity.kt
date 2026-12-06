package com.sunrise.trae.autocontinue

import com.intellij.openapi.project.Project
import com.intellij.openapi.startup.ProjectActivity

class AutoContinueStartupActivity : ProjectActivity {
    override suspend fun execute(project: Project) {
        val settings = AutoContinueSettings.getInstance().state
        if (settings.enabled) {
            AutoContinueService.getInstance().start()
        }
    }
}
