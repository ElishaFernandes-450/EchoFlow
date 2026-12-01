import AppKit
import SwiftUI
import ApplicationServices

struct Lang: Identifiable {
    let id: String
    let name: String
}

struct SettingsView: View {
    @AppStorage("cleanup") private var cleanup = "local"
    @AppStorage("geminiKey") private var geminiKey = ""
    @AppStorage("geminiModel") private var geminiModel = "gemini-flash-lite-latest"
    @AppStorage("lang") private var lang = "en-IN"
    @AppStorage("tone") private var tone = "natural"
    @AppStorage("words") private var words = ""

    @State private var trusted = AXIsProcessTrusted()
    @State private var testResult = ""

    private static let langs: [Lang] = [
        Lang(id: "en-IN", name: "English (India)"),
        Lang(id: "en-US", name: "English (US)"),
        Lang(id: "en-GB", name: "English (UK)"),
        Lang(id: "en-AU", name: "English (Australia)"),
        Lang(id: "hi-IN", name: "Hindi"),
        Lang(id: "mr-IN", name: "Marathi"),
        Lang(id: "ta-IN", name: "Tamil"),
        Lang(id: "te-IN", name: "Telugu"),
        Lang(id: "gu-IN", name: "Gujarati"),
        Lang(id: "bn-IN", name: "Bengali"),
        Lang(id: "es-ES", name: "Spanish"),
        Lang(id: "fr-FR", name: "French"),
        Lang(id: "de-DE", name: "German"),
        Lang(id: "ar-AE", name: "Arabic")
    ]

    var body: some View {
        Form {
            Section("How to use") {
                Text("Hold the Fn key and talk, then let go. Or press ⌥Space to start and press it again to stop. The text is typed into the app you are using.")
                    .font(.callout)
                Text("If Fn opens the emoji picker, open System Settings, then Keyboard, and set the 🌐 key to \"Do Nothing\" if you see that option.")
                    .font(.footnote)
                    .foregroundColor(.secondary)
            }

            Section("Permissions") {
                HStack {
                    Text("Accessibility (auto-paste and the Fn key)")
                    Spacer()
                    Text(trusted ? "On" : "Off")
                        .foregroundColor(trusted ? .green : .orange)
                }
                Button("Allow Accessibility…") {
                    _ = AXIsProcessTrustedWithOptions(["AXTrustedCheckOptionPrompt": true] as CFDictionary)
                }
                Button("Allow Input Monitoring (for the Fn key)…") {
                    _ = CGRequestListenEventAccess()
                    open("Privacy_ListenEvent")
                }
                Text("The microphone and Speech Recognition are asked the first time you talk. After you change a permission, quit EchoFlow from the menu bar and open it again.")
                    .font(.footnote)
                    .foregroundColor(.secondary)
            }

            Section("Speech") {
                Picker("Language", selection: $lang) {
                    ForEach(Self.langs) { l in
                        Text(l.name).tag(l.id)
                    }
                }
                Text("For offline use, add the language under System Settings, Keyboard, Dictation.")
                    .font(.footnote)
                    .foregroundColor(.secondary)
            }

            Section("Cleanup") {
                Picker("Cleanup", selection: $cleanup) {
                    Text("Free basic cleanup (offline, no key)").tag("local")
                    Text("Free Gemini AI polish (needs a free key)").tag("gemini")
                }
                Picker("Tone", selection: $tone) {
                    Text("Natural").tag("natural")
                    Text("Professional").tag("formal")
                    Text("Casual").tag("casual")
                }
                SecureField("Gemini API key (free from aistudio.google.com)", text: $geminiKey)
                TextField("Gemini model name", text: $geminiModel)
                HStack {
                    Button("Test Gemini key") { test() }
                    Text(testResult)
                        .font(.footnote)
                        .foregroundColor(.secondary)
                }
                Text("The free Gemini key has daily limits, and Google may use free-tier text to improve its products. If it fails or runs out, EchoFlow uses the free basic cleanup instead.")
                    .font(.footnote)
                    .foregroundColor(.secondary)
            }

            Section("My words (names and special spellings)") {
                TextField("One per line, e.g. RYLA, Fernandes, WorshipFlow", text: $words, axis: .vertical)
                    .lineLimit(2...6)
            }
        }
        .formStyle(.grouped)
        .frame(width: 500, height: 700)
        .onReceive(Timer.publish(every: 1.5, on: .main, in: .common).autoconnect()) { _ in
            trusted = AXIsProcessTrusted()
        }
    }

    private func open(_ pane: String) {
        if let url = URL(string: "x-apple.systempreferences:com.apple.preference.security?\(pane)") {
            NSWorkspace.shared.open(url)
        }
    }

    private func test() {
        let key = geminiKey.trimmingCharacters(in: .whitespacesAndNewlines)
        if key.isEmpty {
            testResult = "Paste a key first."
            return
        }
        testResult = "Testing…"
        Cleaner.gemini("um so this is is a test of the the free AI cleanup", key: key) { text, err in
            DispatchQueue.main.async {
                if let text = text {
                    testResult = "Works: " + text
                } else {
                    testResult = "Did not work: " + (err ?? "")
                }
            }
        }
    }
}
