import AppKit
import ApplicationServices

enum Paster {
    /// Puts the text on the clipboard and presses Cmd+V in the app you are using.
    /// Returns false if it could only copy (Accessibility permission missing).
    @discardableResult
    static func paste(_ text: String) -> Bool {
        let pb = NSPasteboard.general
        let saved = pb.string(forType: .string)
        pb.clearContents()
        pb.setString(text, forType: .string)

        guard AXIsProcessTrusted() else { return false }

        let src = CGEventSource(stateID: .combinedSessionState)
        let down = CGEvent(keyboardEventSource: src, virtualKey: 9, keyDown: true)   // 9 = "V"
        down?.flags = .maskCommand
        let up = CGEvent(keyboardEventSource: src, virtualKey: 9, keyDown: false)
        up?.flags = .maskCommand
        down?.post(tap: .cghidEventTap)
        up?.post(tap: .cghidEventTap)

        // give the other app a moment to paste, then put your old clipboard back
        DispatchQueue.main.asyncAfter(deadline: .now() + 0.7) {
            pb.clearContents()
            if let s = saved { pb.setString(s, forType: .string) }
        }
        return true
    }
}
