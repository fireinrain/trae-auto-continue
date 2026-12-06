import * as vscode from 'vscode';
import * as fs from 'fs';
import * as path from 'path';

let statusBarItem: vscode.StatusBarItem | undefined;
let pollTimer: NodeJS.Timeout | undefined;
let output: vscode.OutputChannel | undefined;
let lastTriggerAt = 0;
let isTriggering = false;

type Config = {
  enabled: boolean;
  pollIntervalMs: number;
  commandIds: string[];
  buttonTexts: string[];
  cooldownMs: number;
  logToOutput: boolean;
  notifyOnToggle: boolean;
};

function getConfig(): Config {
  const cfg = vscode.workspace.getConfiguration('traeAutoContinue');
  return {
    enabled: cfg.get<boolean>('enabled', false),
    pollIntervalMs: cfg.get<number>('pollIntervalMs', 2000),
    commandIds: cfg.get<string[]>('commandIds', []),
    buttonTexts: cfg.get<string[]>('buttonTexts', ['Continue', '继续']),
    cooldownMs: cfg.get<number>('cooldownMs', 3000),
    logToOutput: cfg.get<boolean>('logToOutput', true),
    notifyOnToggle: cfg.get<boolean>('notifyOnToggle', true),
  };
}

function log(message: string): void {
  const cfg = getConfig();
  if (!cfg.logToOutput) return;
  if (!output) return;
  const ts = new Date().toISOString();
  output.appendLine(`[${ts}] ${message}`);
}

function isZh(): boolean {
  return (vscode.env.language || '').toLowerCase().startsWith('zh');
}

function t(en: string, zh: string): string {
  return isZh() ? zh : en;
}

function updateStatusBar(): void {
  if (!statusBarItem) return;
  const cfg = getConfig();
  const on = cfg.enabled;
  const commandCount = cfg.commandIds.filter((id) => id.trim()).length;
  statusBarItem.text = on
    ? `$(debug-continue) ${t('Trae Auto Continue: ON', 'Trae 自动继续：已开启')}`
    : `$(debug-stop) ${t('Trae Auto Continue: OFF', 'Trae 自动继续：已关闭')}`;
  statusBarItem.tooltip = on
    ? t(
        `Trae Auto Continue is ON (${commandCount} command ID(s)). Click to toggle.`,
        `Trae 自动继续已开启（${commandCount} 个命令 ID）。点击切换。`
      )
    : t(
        'Trae Auto Continue is OFF. Click to toggle.',
        'Trae 自动继续已关闭。点击切换。'
      );
  statusBarItem.backgroundColor = on ? undefined : new vscode.ThemeColor('statusBarItem.warningBackground');
  statusBarItem.show();
}

async function setEnabled(enabled: boolean): Promise<void> {
  const cfg = vscode.workspace.getConfiguration('traeAutoContinue');
  await cfg.update('enabled', enabled, vscode.ConfigurationTarget.Global);
  updateStatusBar();
  restartPolling();
  const current = getConfig();
  log(`Enabled set to ${enabled}`);
  if (current.notifyOnToggle) {
    const msg = enabled
      ? t('Trae Auto Continue: ON', 'Trae 自动继续：已开启')
      : t('Trae Auto Continue: OFF', 'Trae 自动继续：已关闭');
    void vscode.window.showInformationMessage(msg);
  }
}

async function toggleEnabled(): Promise<void> {
  const cfg = getConfig();
  await setEnabled(!cfg.enabled);
}

async function runConfiguredCommands(reason: string): Promise<void> {
  const cfg = getConfig();
  if (!cfg.enabled && reason === 'poll') return;
  if (cfg.commandIds.length === 0) {
    if (reason !== 'poll') {
      void vscode.window.showWarningMessage(
        t(
          'Trae Auto Continue: no commandIds configured. Use "Show Candidate Continue Commands" to discover and configure command IDs, or use the DevTools fallback script.',
          'Trae 自动继续：尚未配置 commandIds。请使用“查看候选 Continue 命令”发现并配置，或使用 DevTools 兜底脚本。'
        )
      );
    }
    return;
  }

  const now = Date.now();
  if (reason === 'poll' && now - lastTriggerAt < cfg.cooldownMs) {
    return;
  }
  if (isTriggering) return;

  isTriggering = true;
  lastTriggerAt = now;
  let executedId: string | undefined;
  try {
    for (const commandId of cfg.commandIds) {
      const trimmed = commandId.trim();
      if (!trimmed) continue;
      try {
        await vscode.commands.executeCommand(trimmed);
        executedId = trimmed;
        log(`Executed command (${reason}): ${trimmed}`);
        // commandIds are alternative candidates, not a sequence: stop after the first success.
        break;
      } catch (err) {
        // Best-effort: command may not exist or may not be applicable in current context.
        log(`Command failed (${reason}): ${trimmed} -> ${String(err)}`);
      }
    }
  } finally {
    isTriggering = false;
  }

  if (reason === 'manual') {
    if (executedId) {
      void vscode.window.showInformationMessage(
        t(`Trae Auto Continue: executed "${executedId}".`, `Trae 自动继续：已执行 “${executedId}”。`)
      );
    } else {
      void vscode.window.showWarningMessage(
        t(
          'Trae Auto Continue: none of the configured command IDs could be executed.',
          'Trae 自动继续：配置的命令 ID 均执行失败。'
        )
      );
    }
  }
}

function stopPolling(): void {
  if (pollTimer) {
    clearInterval(pollTimer);
    pollTimer = undefined;
  }
}

function restartPolling(): void {
  stopPolling();
  const cfg = getConfig();
  if (!cfg.enabled) {
    log('Polling stopped (disabled).');
    return;
  }
  const interval = Math.max(500, cfg.pollIntervalMs || 2000);
  pollTimer = setInterval(() => {
    void runConfiguredCommands('poll');
  }, interval);
  log(`Polling started (interval=${interval}ms, commands=${cfg.commandIds.length}).`);
}

function isCandidateCommand(id: string): boolean {
  const lower = id.toLowerCase();
  const keywords = ['continue', 'resume', 'trae', 'chat', 'agent', 'icube', 'marscode'];
  return keywords.some((k) => lower.includes(k));
}

async function showCandidateCommands(): Promise<void> {
  const all = await vscode.commands.getCommands(true);
  const candidates = all.filter(isCandidateCommand).sort((a, b) => a.localeCompare(b));
  const cfg = getConfig();

  if (candidates.length === 0) {
    void vscode.window.showInformationMessage(
      t(
        'No candidate commands found containing continue/trae/chat/agent. You can still use the DevTools fallback script.',
        '未找到包含 continue/trae/chat/agent 的候选命令。你仍可使用 DevTools 兜底脚本。'
      )
    );
    return;
  }

  const picks = candidates.map((id) => ({
    label: id,
    picked: cfg.commandIds.includes(id),
    description: cfg.commandIds.includes(id) ? 'configured' : undefined,
  }));

  const selected = await vscode.window.showQuickPick(picks, {
    canPickMany: true,
    title: t('Select command IDs to auto-run (best-effort)', '选择要自动执行的命令 ID（best-effort）'),
    placeHolder: t(
      'Pick Trae/Continue related commands to save into traeAutoContinue.commandIds',
      '选择 Trae/Continue 相关命令，保存到 traeAutoContinue.commandIds'
    ),
  });

  if (!selected) return;

  const next = selected.map((s) => s.label);
  await vscode.workspace.getConfiguration('traeAutoContinue').update('commandIds', next, vscode.ConfigurationTarget.Global);
  log(`Configured commandIds: ${next.join(', ') || '(none)'}`);
  void vscode.window.showInformationMessage(
    t(`Trae Auto Continue: saved ${next.length} command ID(s).`, `Trae 自动继续：已保存 ${next.length} 个命令 ID。`)
  );
  restartPolling();
}

async function copyDevtoolsFallbackScript(context: vscode.ExtensionContext): Promise<void> {
  const scriptPath = path.join(context.extensionPath, 'scripts', 'devtools-auto-continue.js');
  try {
    const content = fs.readFileSync(scriptPath, 'utf8');
    await vscode.env.clipboard.writeText(content);
    log(`Copied DevTools fallback script to clipboard from ${scriptPath}`);
    void vscode.window.showInformationMessage(
      t(
        'Trae Auto Continue: DevTools fallback script copied to clipboard. Open Developer Tools -> Console, paste and run it.',
        'Trae 自动继续：DevTools 兜底脚本已复制到剪贴板。请打开 Developer Tools -> Console，粘贴并回车执行。'
      )
    );
  } catch (err) {
    void vscode.window.showErrorMessage(
      t(`Failed to read/copy fallback script: ${String(err)}`, `读取/复制兜底脚本失败：${String(err)}`)
    );
  }
}

export function activate(context: vscode.ExtensionContext): void {
  output = vscode.window.createOutputChannel('Trae Auto Continue');
  context.subscriptions.push(output);

  statusBarItem = vscode.window.createStatusBarItem(vscode.StatusBarAlignment.Right, 100);
  statusBarItem.command = 'traeAutoContinue.toggle';
  context.subscriptions.push(statusBarItem);

  context.subscriptions.push(
    vscode.commands.registerCommand('traeAutoContinue.toggle', toggleEnabled),
    vscode.commands.registerCommand('traeAutoContinue.enable', () => setEnabled(true)),
    vscode.commands.registerCommand('traeAutoContinue.disable', () => setEnabled(false)),
    vscode.commands.registerCommand('traeAutoContinue.showCandidateCommands', showCandidateCommands),
    vscode.commands.registerCommand('traeAutoContinue.copyDevtoolsFallbackScript', () => copyDevtoolsFallbackScript(context)),
    vscode.commands.registerCommand('traeAutoContinue.runOnce', () => runConfiguredCommands('manual'))
  );

  context.subscriptions.push(
    vscode.workspace.onDidChangeConfiguration((e) => {
      if (e.affectsConfiguration('traeAutoContinue')) {
        updateStatusBar();
        restartPolling();
        log('Configuration changed; polling restarted.');
      }
    })
  );

  updateStatusBar();
  restartPolling();

  const cfg = getConfig();
  log(`Extension activated. enabled=${cfg.enabled}, interval=${cfg.pollIntervalMs}ms, commands=${cfg.commandIds.length}`);
}

export function deactivate(): void {
  stopPolling();
  log('Extension deactivated.');
}