package com.sunrise.trae.autocontinue

import com.intellij.notification.NotificationGroupManager
import com.intellij.notification.NotificationType
import com.intellij.openapi.Disposable
import com.intellij.openapi.application.ApplicationManager
import com.intellij.openapi.diagnostic.Logger
import java.awt.Component
import java.awt.Container
import java.awt.Window
import java.awt.event.MouseEvent
import java.util.Collections
import java.util.IdentityHashMap
import java.util.WeakHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import javax.swing.AbstractButton
import javax.swing.JButton
import javax.swing.JLabel
import javax.swing.SwingUtilities

class AutoContinueService : Disposable {

    private val log = Logger.getInstance(AutoContinueService::class.java)
    private var scheduler: ScheduledExecutorService? = null
    private var scheduledTask: ScheduledFuture<*>? = null
    private val lastClickTimes: MutableMap<Component, Long> = Collections.synchronizedMap(IdentityHashMap())
    private val lastJcefInjectTimes: MutableMap<Component, Long> = Collections.synchronizedMap(WeakHashMap())
    @Volatile
    private var started = false

    fun start() {
        synchronized(this) {
            if (started) return
            val settings = AutoContinueSettings.getInstance().state
            if (!settings.enabled) {
                logInfo("AutoContinueService not started because it is disabled.")
                return
            }
            val executor = Executors.newSingleThreadScheduledExecutor { r ->
                Thread(r, "trae-auto-continue-scanner").apply { isDaemon = true }
            }
            scheduler = executor
            val interval = settings.pollIntervalMs.coerceAtLeast(300).toLong()
            scheduledTask = executor.scheduleWithFixedDelay({
                try {
                    scanOnEdt()
                } catch (t: Throwable) {
                    log.warn("Trae Auto Continue scan failed", t)
                }
            }, 1000L, interval, TimeUnit.MILLISECONDS)
            started = true
            logInfo("AutoContinueService started (interval=${interval}ms).")
        }
    }

    fun stop() {
        synchronized(this) {
            started = false
            scheduledTask?.cancel(false)
            scheduledTask = null
            scheduler?.shutdownNow()
            scheduler = null
            logInfo("AutoContinueService stopped.")
        }
    }

    fun restart() {
        stop()
        start()
    }

    fun isRunning(): Boolean = started

    private fun scanOnEdt() {
        val settings = AutoContinueSettings.getInstance().state
        if (!settings.enabled) return
        if (SwingUtilities.isEventDispatchThread()) {
            scanAndClick(settings)
        } else {
            ApplicationManager.getApplication().invokeLater {
                if (!AutoContinueSettings.getInstance().state.enabled) return@invokeLater
                try {
                    scanAndClick(AutoContinueSettings.getInstance().state)
                } catch (t: Throwable) {
                    log.warn("Trae Auto Continue EDT scan failed", t)
                }
            }
        }
    }

    private fun scanAndClick(settings: AutoContinueSettings.State) {
        val windows = Window.getWindows()
        for (window in windows) {
            if (!window.isShowing) continue
            scanContainer(window, settings, windowName(window))
        }
    }

    private fun windowName(window: Window): String {
        return try {
            val name = window.name ?: ""
            val cls = window.javaClass.name ?: ""
            "$name $cls"
        } catch (_: Throwable) {
            window.javaClass.name
        }
    }

    private fun scanContainer(container: Container, settings: AutoContinueSettings.State, contextHint: String) {
        val components = container.components ?: return
        for (component in components) {
            try {
                maybeClick(component, settings, contextHint)
                if (component is Container) {
                    scanContainer(component, settings, contextHint + " " + describe(component))
                }
            } catch (t: Throwable) {
                logDebug("Error scanning component: ${t.message}")
            }
        }
    }

    private fun maybeClick(component: Component, settings: AutoContinueSettings.State, contextHint: String) {
        if (!component.isShowing || !component.isEnabled) return

        // 1) JCEF webview (Trae chat is often rendered via JCEF): inject DOM-click JS.
        maybeInjectJcef(component, settings)

        // 2) Native Swing components: match by text and click.
        val text = extractText(component) ?: return
        if (!matchesButtonText(text, settings.buttonTexts)) return

        if (settings.requireContextHint && !matchesContext(component, contextHint, settings.contextHints)) {
            logDebug("Matched text '$text' but context hint did not match; skipping.")
            return
        }

        if (!isClickableCandidate(component, text)) return
        if (!cooldownPassed(component, settings.clickCooldownMs)) return

        performClick(component, text)
    }

    private fun extractText(component: Component): String? {
        val direct = when (component) {
            is AbstractButton -> component.text ?: component.actionCommand ?: component.toolTipText
            is JLabel -> component.text ?: component.toolTipText
            else -> {
                // Some JetBrains components expose text via getText() reflectively (e.g. ActionLink, LinkLabel).
                val byMethod = tryGetText(component)
                byMethod ?: component.name
            }
        }?.trim()
        if (!direct.isNullOrEmpty()) return direct

        // Fallback: accessible name / tooltip
        val accessible = try { component.accessibleContext?.accessibleName } catch (_: Throwable) { null }
        if (!accessible.isNullOrBlank()) return accessible.trim()
        val tip = (component as? javax.swing.JComponent)?.toolTipText
        if (!tip.isNullOrBlank()) return tip.trim()
        return null
    }

    private fun tryGetText(component: Component): String? {
        return try {
            val method = component.javaClass.methods.firstOrNull { it.name == "getText" && it.parameterCount == 0 }
            val value = method?.invoke(component) as? String
            value?.trim()
        } catch (_: Throwable) {
            null
        }
    }

    private fun matchesButtonText(text: String, candidates: List<String>): Boolean {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return false
        return candidates.any { candidate ->
            val needle = normalize(candidate)
            needle.isNotEmpty() && (normalized == needle || normalized == "▶ $needle" || normalized.contains(needle))
        }
    }

    private fun normalize(s: String): String {
        return s.replace(Regex("<[^>]+>"), " ") // strip simple HTML
            .replace("&nbsp;", " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
    }

    private fun matchesContext(component: Component, contextHint: String, hints: List<String>): Boolean {
        val haystack = (contextHint + " " + describe(component) + " " + (component.parent?.let { describe(it) } ?: "")).lowercase()
        return hints.any { h -> h.isNotBlank() && haystack.contains(h.lowercase()) }
    }

    private fun describe(component: Component): String {
        val cls = component.javaClass.name
        val name = component.name ?: ""
        val tip = (component as? javax.swing.JComponent)?.toolTipText ?: ""
        return "$cls $name $tip"
    }

    private fun maybeInjectJcef(component: Component, settings: AutoContinueSettings.State) {
        val clsName = component.javaClass.name
        if (!clsName.contains("JBCef", ignoreCase = true) && !clsName.contains("CefBrowser", ignoreCase = true)) return

        val now = System.currentTimeMillis()
        val last = lastJcefInjectTimes[component] ?: 0L
        val interval = settings.pollIntervalMs.coerceAtLeast(500).toLong()
        if (now - last < interval) return
        lastJcefInjectTimes[component] = now

        try {
            val js = buildJcefClickScript(settings)
            // Try common JBCefBrowser APIs via reflection.
            val getCefBrowser = component.javaClass.methods.firstOrNull { it.name == "getCefBrowser" && it.parameterCount == 0 }
            val cefBrowser = getCefBrowser?.invoke(component)
            if (cefBrowser != null) {
                val exec = cefBrowser.javaClass.methods.firstOrNull {
                    it.name == "executeJavaScript" && it.parameterCount >= 3
                }
                if (exec != null) {
                    exec.invoke(cefBrowser, js, "", 0)
                    logDebug("Injected continue-click JS into JCEF component: $clsName")
                    return
                }
            }

            // Fallback: some wrappers expose executeJavaScript directly.
            val execDirect = component.javaClass.methods.firstOrNull {
                it.name == "executeJavaScript" && it.parameterCount >= 1
            }
            if (execDirect != null) {
                if (execDirect.parameterCount == 1) {
                    execDirect.invoke(component, js)
                } else if (execDirect.parameterCount >= 3) {
                    execDirect.invoke(component, js, "", 0)
                }
                logDebug("Injected continue-click JS via direct executeJavaScript: $clsName")
            }
        } catch (t: Throwable) {
            logDebug("JCEF injection failed for ${component.javaClass.name}: ${t.message}")
        }
    }

    private fun buildJcefClickScript(settings: AutoContinueSettings.State): String {
        val texts = settings.buttonTexts
            .filter { it.isNotBlank() }
            .joinToString(", ") { ""${it.replace("\\", "\\\\").replace(""", "\\"")}"" }
        val cooldown = settings.clickCooldownMs.coerceAtLeast(0)
        return """
            (function(){
              try {
                const BUTTON_TEXTS = [$texts];
                const COOLDOWN_MS = $cooldown;
                const now = Date.now();
                const norm = (s) => (s||'').replace(/\s+/g,' ').trim().toLowerCase();
                const texts = BUTTON_TEXTS.map(norm).filter(Boolean);
                const match = (el) => {
                  const t = norm(el.innerText || el.textContent || el.value || el.getAttribute('aria-label') || el.getAttribute('title'));
                  if (!t) return false;
                  return texts.some(x => t === x || t.includes(x));
                };
                const visible = (el) => {
                  if (!el || !el.getBoundingClientRect) return false;
                  const st = window.getComputedStyle(el);
                  if (!st || st.display === 'none' || st.visibility === 'hidden' || st.opacity === '0') return false;
                  const r = el.getBoundingClientRect();
                  return r.width > 0 && r.height > 0;
                };
                const clickable = (el) => {
                  if (!el || el.disabled) return false;
                  if (el.getAttribute && el.getAttribute('aria-disabled') === 'true') return false;
                  return visible(el);
                };
                const key = '__traeAutoContinueLastClick';
                const selectors = [
                  '.agent-error-wrap .icube-alert-action',
                  '.agent-error-wrap button',
                  '.icube-alert-action',
                  '[class*="continue" i] button',
                  'button',
                  '[role="button"]',
                  'a'
                ];
                const seen = new Set();
                const nodes = [];
                for (const sel of selectors) {
                  let found = [];
                  try { found = Array.from(document.querySelectorAll(sel)); } catch(e) {}
                  for (const n of found) {
                    if (!seen.has(n)) { seen.add(n); nodes.push(n); }
                  }
                }
                for (const el of nodes) {
                  if (!(el instanceof HTMLElement)) continue;
                  if (!clickable(el)) continue;
                  if (!match(el)) continue;
                  const last = Number(el[key] || 0);
                  if (now - last < COOLDOWN_MS) continue;
                  el[key] = now;
                  try {
                    el.dispatchEvent(new MouseEvent('mouseover', {bubbles:true}));
                    el.dispatchEvent(new MouseEvent('mousedown', {bubbles:true}));
                    el.dispatchEvent(new MouseEvent('mouseup', {bubbles:true}));
                    el.click();
                    console.log('[TraeAutoContinue][JCEF] clicked', (el.innerText||el.textContent||'').trim());
                    return;
                  } catch(e) {
                    console.warn('[TraeAutoContinue][JCEF] click failed', e);
                  }
                }
              } catch(e) {
                // ignore
              }
            })();
        """.trimIndent()
    }

    private fun isClickableCandidate(component: Component, text: String): Boolean {
        // Prefer actual buttons / action-like components.
        if (component is JButton) return true
        if (component is AbstractButton) return true

        val cls = component.javaClass.name.lowercase()
        val looksLikeAction = cls.contains("actionlink") ||
                cls.contains("linklabel") ||
                cls.contains("hyperlink") ||
                cls.contains("button") ||
                cls.contains("inlay")

        if (looksLikeAction) return true

        // Fallback: component has getText() and is a JComponent that looks clickable in AI tool windows.
        // Avoid clicking plain labels unless class name suggests it's interactive.
        if (component is JLabel) {
            return cls.contains("link") || cls.contains("button") || cls.contains("action")
        }

        return false
    }

    private fun cooldownPassed(component: Component, cooldownMs: Int): Boolean {
        val now = System.currentTimeMillis()
        val last = lastClickTimes[component] ?: 0L
        if (now - last < cooldownMs.coerceAtLeast(0)) return false
        lastClickTimes[component] = now
        return true
    }

    private fun performClick(component: Component, text: String) {
        try {
            when (component) {
                is AbstractButton -> {
                    logInfo("Clicking button: '$text' (${component.javaClass.name})")
                    component.doClick()
                }
                else -> {
                    // Try synthetic mouse click for link-like components.
                    logInfo("Clicking component via mouse event: '$text' (${component.javaClass.name})")
                    val w = component.width.coerceAtLeast(1)
                    val h = component.height.coerceAtLeast(1)
                    val x = w / 2
                    val y = h / 2
                    val now = System.currentTimeMillis()
                    val press = MouseEvent(component, MouseEvent.MOUSE_PRESSED, now, 0, x, y, 1, false, MouseEvent.BUTTON1)
                    val release = MouseEvent(component, MouseEvent.MOUSE_RELEASED, now + 10, 0, x, y, 1, false, MouseEvent.BUTTON1)
                    val click = MouseEvent(component, MouseEvent.MOUSE_CLICKED, now + 20, 0, x, y, 1, false, MouseEvent.BUTTON1)
                    component.dispatchEvent(press)
                    component.dispatchEvent(release)
                    component.dispatchEvent(click)
                }
            }
        } catch (t: Throwable) {
            log.warn("Failed to click '$text' on ${component.javaClass.name}", t)
        }
    }

    private fun logInfo(message: String) {
        log.info("[TraeAutoContinue] $message")
        val settings = AutoContinueSettings.getInstance().state
        if (settings.debugLog) {
            println("[TraeAutoContinue] $message")
        }
    }

    private fun logDebug(message: String) {
        val settings = AutoContinueSettings.getInstance().state
        if (settings.debugLog) {
            log.info("[TraeAutoContinue][debug] $message")
        }
    }

    fun notify(message: String, type: NotificationType = NotificationType.INFORMATION) {
        try {
            NotificationGroupManager.getInstance()
                .getNotificationGroup("Trae Auto Continue")
                .createNotification(message, type)
                .notify(null)
        } catch (_: Throwable) {
            // Notification group may not be available in some test contexts.
        }
    }

    override fun dispose() {
        stop()
    }

    companion object {
        fun getInstance(): AutoContinueService {
            return ApplicationManager.getApplication().getService(AutoContinueService::class.java)
        }
    }
}
