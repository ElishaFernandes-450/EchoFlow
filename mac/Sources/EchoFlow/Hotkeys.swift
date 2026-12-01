import AppKit
import ApplicationServices
import Carbon.HIToolbox

/// Option+Space = start / stop.   Hold Fn = talk while held.
final class Hotkeys {
    static let shared = Hotkeys()

    var onToggle: (() -> Void)?
    var onHoldStart: (() -> Void)?
    var onHoldEnd: (() -> Void)?

    private var hotKeyRef: EventHotKeyRef?
    private var monitor: Any?
    private var fnDown = false
    private var wasTrusted = false
    private var timer: Timer?

    func start() {
        // Option + Space (works without any permission)
        var spec = EventTypeSpec(eventClass: OSType(kEventClassKeyboard), eventKind: UInt32(kEventHotKeyPressed))
        InstallEventHandler(GetApplicationEventTarget(), { _, _, _ -> OSStatus in
            DispatchQueue.main.async { Hotkeys.shared.onToggle?() }
            return noErr
        }, 1, &spec, nil, nil)
        let hotKeyID = EventHotKeyID(signature: OSType(0x54464C57), id: 1)
        RegisterEventHotKey(UInt32(kVK_Space), UInt32(optionKey), hotKeyID, GetApplicationEventTarget(), 0, &hotKeyRef)

        // Fn hold-to-talk (needs Accessibility / Input Monitoring permission)
        installMonitor()
        timer = Timer.scheduledTimer(withTimeInterval: 2, repeats: true) { [weak self] _ in
            guard let self = self else { return }
            let trusted = AXIsProcessTrusted()
            if trusted && !self.wasTrusted { self.installMonitor() }   // permission was just granted
            self.wasTrusted = trusted
        }
    }

    private func installMonitor() {
        if let m = monitor { NSEvent.removeMonitor(m) }
        fnDown = false
        monitor = NSEvent.addGlobalMonitorForEvents(matching: .flagsChanged) { [weak self] event in
            guard let self = self else { return }
            let down = event.modifierFlags.contains(.function)
            if down && !self.fnDown {
                self.fnDown = true
                self.onHoldStart?()
            } else if !down && self.fnDown {
                self.fnDown = false
                self.onHoldEnd?()
            }
        }
    }
}
