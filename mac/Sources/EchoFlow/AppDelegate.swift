import AppKit
import SwiftUI

final class AppDelegate: NSObject, NSApplicationDelegate {
    private var statusItem: NSStatusItem!
    private var toggleItem: NSMenuItem!
    private let dictation = Dictation()
    private let hud = HUD()
    private var settingsWindow: NSWindow?

    func applicationDidFinishLaunching(_ notification: Notification) {
        buildMainMenu()

        statusItem = NSStatusBar.system.statusItem(withLength: NSStatusItem.variableLength)
        setIcon("waveform")

        let menu = NSMenu()
        toggleItem = NSMenuItem(title: "Start dictation (⌥Space)", action: #selector(toggleDictation), keyEquivalent: "")
        toggleItem.target = self
        menu.addItem(toggleItem)
        menu.addItem(.separator())
        let settings = NSMenuItem(title: "Settings…", action: #selector(openSettings), keyEquivalent: ",")
        settings.target = self
        menu.addItem(settings)
        menu.addItem(.separator())
        menu.addItem(withTitle: "Quit EchoFlow", action: #selector(NSApplication.terminate(_:)), keyEquivalent: "q")
        statusItem.menu = menu

        dictation.onState = { [weak self] state, message in
            self?.handle(state, message)
        }

        let hk = Hotkeys.shared
        hk.onToggle = { [weak self] in self?.dictation.toggle() }
        hk.onHoldStart = { [weak self] in self?.dictation.start() }
        hk.onHoldEnd = { [weak self] in self?.dictation.stop() }
        hk.start()

        if !UserDefaults.standard.bool(forKey: "onboarded") {
            UserDefaults.standard.set(true, forKey: "onboarded")
            openSettings()
        }
    }

    @objc private func toggleDictation() {
        dictation.toggle()
    }

    @objc private func openSettings() {
        if settingsWindow == nil {
            let w = NSWindow(contentViewController: NSHostingController(rootView: SettingsView()))
            w.title = "EchoFlow Settings"
            w.styleMask = [.titled, .closable]
            w.isReleasedWhenClosed = false
            settingsWindow = w
        }
        NSApp.activate(ignoringOtherApps: true)
        settingsWindow?.center()
        settingsWindow?.makeKeyAndOrderFront(nil)
    }

    private func setIcon(_ symbol: String) {
        let img = NSImage(systemSymbolName: symbol, accessibilityDescription: "EchoFlow")
        img?.isTemplate = true
        statusItem.button?.image = img
    }

    private func handle(_ state: DictState, _ message: String) {
        switch state {
        case .idle:
            setIcon("waveform")
            toggleItem.title = "Start dictation (⌥Space)"
            if message.isEmpty {
                hud.hide()
            } else {
                hud.show(message)
                hud.hide(after: 2.5)
            }
        case .starting:
            setIcon("mic.fill")
            toggleItem.title = "Stop dictation"
            hud.show("Starting…")
        case .listening:
            setIcon("mic.fill")
            toggleItem.title = "Stop dictation"
            hud.show("🔴  Listening… let go of Fn or press ⌥Space")
        case .thinking:
            setIcon("ellipsis")
            toggleItem.title = "Working…"
            hud.show("✨  Polishing…")
        }
    }

    // A menu-bar app has no menu bar of its own, so Cmd+V / Cmd+C would not work in the
    // Settings text boxes. This hidden menu makes them work.
    private func buildMainMenu() {
        let main = NSMenu()
        let appItem = NSMenuItem()
        main.addItem(appItem)
        let appMenu = NSMenu()
        appItem.submenu = appMenu
        appMenu.addItem(withTitle: "Quit EchoFlow", action: #selector(NSApplication.terminate(_:)), keyEquivalent: "q")

        let editItem = NSMenuItem()
        main.addItem(editItem)
        let edit = NSMenu(title: "Edit")
        editItem.submenu = edit
        edit.addItem(withTitle: "Cut", action: #selector(NSText.cut(_:)), keyEquivalent: "x")
        edit.addItem(withTitle: "Copy", action: #selector(NSText.copy(_:)), keyEquivalent: "c")
        edit.addItem(withTitle: "Paste", action: #selector(NSText.paste(_:)), keyEquivalent: "v")
        edit.addItem(withTitle: "Select All", action: #selector(NSText.selectAll(_:)), keyEquivalent: "a")
        NSApp.mainMenu = main
    }
}
