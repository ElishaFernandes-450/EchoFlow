import AVFoundation
import Speech

enum DictState {
    case idle, starting, listening, thinking
}

/// Records from the microphone, turns speech into text with Apple's free on-device recognizer,
/// cleans it up, and pastes it into the app you are using.
final class Dictation {
    var onState: ((DictState, String) -> Void)?
    private(set) var state: DictState = .idle

    private let engine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private var recognizer: SFSpeechRecognizer?
    private var latest = ""
    private var cleaning = false
    private var pendingStop = false
    private var failSafe: DispatchWorkItem?
    private var sessionId = 0

    private func setState(_ s: DictState, _ message: String = "") {
        state = s
        onState?(s, message)
    }

    func toggle() {
        switch state {
        case .idle: start()
        case .starting, .listening: stop()
        case .thinking: break
        }
    }

    func start() {
        guard state == .idle else { return }
        sessionId += 1
        pendingStop = false
        setState(.starting)
        AVCaptureDevice.requestAccess(for: .audio) { granted in
            DispatchQueue.main.async {
                guard granted else {
                    self.fail("Allow the microphone in System Settings → Privacy & Security")
                    return
                }
                SFSpeechRecognizer.requestAuthorization { status in
                    DispatchQueue.main.async {
                        guard status == .authorized else {
                            self.fail("Allow Speech Recognition in System Settings → Privacy & Security")
                            return
                        }
                        self.begin()
                    }
                }
            }
        }
    }

    private func begin() {
        guard state == .starting else { return }
        let localeId = UserDefaults.standard.string(forKey: "lang") ?? "en-IN"
        guard let rec = SFSpeechRecognizer(locale: Locale(identifier: localeId)) ?? SFSpeechRecognizer(),
              rec.isAvailable else {
            fail("Speech recognition is not available for this language")
            return
        }
        recognizer = rec

        let req = SFSpeechAudioBufferRecognitionRequest()
        req.shouldReportPartialResults = true
        req.addsPunctuation = true
        if rec.supportsOnDeviceRecognition {
            req.requiresOnDeviceRecognition = true   // free, private, works offline
        }
        request = req
        latest = ""

        let sid = sessionId
        task = rec.recognitionTask(with: req) { [weak self] result, error in
            DispatchQueue.main.async {
                guard let self = self, self.sessionId == sid else { return }
                if let r = result {
                    self.latest = r.bestTranscription.formattedString
                    if r.isFinal { self.finish() }
                } else if error != nil {
                    self.finish()
                }
            }
        }

        let input = engine.inputNode
        let format = input.outputFormat(forBus: 0)
        guard format.sampleRate > 0 else {
            fail("No microphone found")
            return
        }
        input.removeTap(onBus: 0)
        input.installTap(onBus: 0, bufferSize: 2048, format: format) { buffer, _ in
            req.append(buffer)
        }
        engine.prepare()
        do {
            try engine.start()
        } catch {
            fail("Could not open the microphone")
            return
        }
        setState(.listening)
        if pendingStop {
            pendingStop = false
            stop()
        }
    }

    func stop() {
        if state == .starting {
            pendingStop = true
            return
        }
        guard state == .listening else { return }
        if engine.isRunning { engine.stop() }
        engine.inputNode.removeTap(onBus: 0)
        request?.endAudio()
        setState(.thinking)

        let sid = sessionId
        let work = DispatchWorkItem { [weak self] in
            if let s = self, s.sessionId == sid { s.finish() }
        }
        failSafe = work
        DispatchQueue.main.asyncAfter(deadline: .now() + 2.5, execute: work)
    }

    private func finish() {
        guard !cleaning, state == .listening || state == .thinking else { return }
        cleaning = true
        failSafe?.cancel()
        if engine.isRunning { engine.stop() }
        engine.inputNode.removeTap(onBus: 0)
        task?.cancel()
        task = nil
        request = nil

        let raw = latest.trimmingCharacters(in: .whitespacesAndNewlines)
        if raw.isEmpty {
            cleaning = false
            setState(.idle, "Did not catch that")
            return
        }
        setState(.thinking)
        Cleaner.clean(raw) { [weak self] text in
            let pasted = Paster.paste(text)
            self?.cleaning = false
            self?.setState(.idle, pasted ? "" : "Copied. Press ⌘V to paste")
        }
    }

    private func fail(_ message: String) {
        if engine.isRunning { engine.stop() }
        engine.inputNode.removeTap(onBus: 0)
        task?.cancel()
        task = nil
        request = nil
        cleaning = false
        pendingStop = false
        sessionId += 1
        setState(.idle, message)
    }
}
