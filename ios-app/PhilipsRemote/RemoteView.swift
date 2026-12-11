import SwiftUI

// MARK: - Building blocks

private let buttonFill = Color(white: 0.16)
private let panelFill = Color(white: 0.11)

/// A remote button: tap to send once; for `repeats` buttons, hold to keep sending (volume, arrows, channels).
struct KeyButton<Label: View>: View {
    @EnvironmentObject var store: RemoteStore
    var key: String?
    var repeats = false
    var height: CGFloat = 50
    var fill: Color = buttonFill
    var corner: CGFloat = 14
    var action: (() -> Void)?
    @ViewBuilder var label: () -> Label

    @State var pressed = false
    @State var timer: Timer?

    var body: some View {
        label()
            .frame(maxWidth: .infinity, minHeight: height, maxHeight: height)
            .background(RoundedRectangle(cornerRadius: corner).fill(fill).brightness(pressed ? 0.12 : 0))
            .scaleEffect(pressed ? 0.95 : 1)
            .animation(.easeOut(duration: 0.08), value: pressed)
            .contentShape(RoundedRectangle(cornerRadius: corner))
            .onTapGesture { fire() }
            .onLongPressGesture(minimumDuration: 0.35, maximumDistance: 30, perform: {
                fire()
                guard repeats else { return }
                timer?.invalidate()
                timer = Timer.scheduledTimer(withTimeInterval: 0.18, repeats: true) { _ in
                    Task { @MainActor in fire() }
                }
            }, onPressingChanged: { isPressing in
                pressed = isPressing
                if !isPressing { timer?.invalidate(); timer = nil }
            })
            .accessibilityAddTraits(.isButton)
    }

    private func fire() {
        if let action = action { action() } else if let key = key { store.press(key) }
    }
}

extension KeyButton where Label == AnyView {
    init(_ key: String, icon: String, text: String? = nil, repeats: Bool = false, height: CGFloat = 50) {
        self.key = key
        self.repeats = repeats
        self.height = height
        self.label = {
            AnyView(
                HStack(spacing: 6) {
                    Image(systemName: icon).font(.system(size: 19, weight: .semibold))
                    if let text = text { Text(text).font(.footnote).foregroundStyle(.secondary) }
                }
            )
        }
    }
}

// MARK: - Remote screen

struct RemoteView: View {
    @EnvironmentObject var store: RemoteStore
    @Binding var tab: ContentView.Tab
    @State private var typing = false
    @State private var typedText = ""

    var body: some View {
        ScrollView {
            VStack(spacing: 12) {
                header
                topSection
                dpad
                row3(("Back", "arrow.uturn.backward", "Back"), ("Home", "house", "Home"), ("Options", "list.bullet", "Options"))
                media
                colours
                rockers
                numbers
            }
            .padding(.horizontal, 16)
            .padding(.bottom, 24)
        }
        .alert("Type on the TV", isPresented: $typing) {
            TextField("Search text", text: $typedText)
            Button("Send") {
                store.sendText(typedText)
                typedText = ""
            }
            Button("Cancel", role: .cancel) { typedText = "" }
        } message: {
            Text("Open a search box on the TV first, then type here.")
        }
    }

    private var header: some View {
        HStack {
            Circle()
                .fill(store.status == .ok ? Color.green : store.status == .error ? Color.red : Color.gray)
                .frame(width: 9, height: 9)
            Text(store.config?.name ?? "TV Remote")
                .font(.title3.bold())
                .lineLimit(1)
            Spacer()
            KeyButton(height: 52, fill: buttonFill, corner: 26, action: { store.power() }) {
                Image(systemName: "power").font(.system(size: 22, weight: .bold)).foregroundStyle(.red)
            }
            .frame(width: 52)
        }
        .padding(.top, 8)
    }

    private var topSection: some View {
        VStack(spacing: 10) {
            KeyButton(height: 40, action: { store.toggleAmbilight() }) {
                Text("ambilight")
                    .font(.system(size: 17, weight: .semibold, design: .rounded))
                    .foregroundStyle(LinearGradient(colors: [.purple, .blue, .cyan, .green, .yellow, .orange, .red],
                                                    startPoint: .leading, endPoint: .trailing))
            }
            HStack(spacing: 10) {
                appTile("NETFLIX", color: .red) { store.launch(named: "Netflix") }
                appTile("Rakuten TV", color: .white) { store.launch(named: "Rakuten") }
            }
            HStack(spacing: 10) {
                appTile("YouTube", color: .white) { store.launch(named: "YouTube") }
                KeyButton(height: 44, action: { tab = .apps }) {
                    Label("All apps", systemImage: "square.grid.2x2").font(.subheadline.weight(.semibold))
                }
            }
            HStack(spacing: 10) {
                KeyButton("Adjust", icon: "slider.horizontal.3", text: "Quick menu")
                KeyButton(action: { typing = true }) {
                    Label("Type", systemImage: "keyboard").font(.footnote)
                }
                KeyButton("Source", icon: "rectangle.portrait.and.arrow.right", text: "Source")
            }
        }
    }

    private func appTile(_ title: String, color: Color, action: @escaping () -> Void) -> some View {
        KeyButton(height: 44, action: action) {
            Text(title).font(.system(size: 16, weight: .heavy)).foregroundStyle(color)
        }
    }

    private var dpad: some View {
        let size = min(UIScreen.main.bounds.width * 0.66, 260)
        return ZStack {
            Circle().fill(panelFill)
            VStack(spacing: 0) {
                arrow("CursorUp", "chevron.up")
                HStack(spacing: 0) {
                    arrow("CursorLeft", "chevron.left")
                    KeyButton(key: "Confirm", height: size * 0.38, fill: buttonFill, corner: size * 0.19) {
                        Text("OK").font(.title3.bold())
                    }
                    .frame(width: size * 0.38)
                    arrow("CursorRight", "chevron.right")
                }
                arrow("CursorDown", "chevron.down")
            }
        }
        .frame(width: size, height: size)
        .padding(.vertical, 4)
    }

    private func arrow(_ key: String, _ icon: String) -> some View {
        KeyButton(key: key, repeats: true, height: UIScreen.main.bounds.width * 0.19, fill: .clear, corner: 40) {
            Image(systemName: icon).font(.system(size: 26, weight: .semibold))
        }
    }

    private func row3(_ a: (String, String, String), _ b: (String, String, String), _ c: (String, String, String)) -> some View {
        HStack(spacing: 10) {
            KeyButton(a.0, icon: a.1, text: a.2)
            KeyButton(b.0, icon: b.1, text: b.2)
            KeyButton(c.0, icon: c.1, text: c.2)
        }
    }

    private var media: some View {
        VStack(spacing: 10) {
            HStack(spacing: 10) {
                KeyButton("Rewind", icon: "backward.fill", height: 44)
                KeyButton("Play", icon: "play.fill", height: 44)
                KeyButton("FastForward", icon: "forward.fill", height: 44)
            }
            HStack(spacing: 10) {
                KeyButton("Stop", icon: "stop.fill", height: 44)
                KeyButton("Pause", icon: "pause.fill", height: 44)
                KeyButton(key: "Record", height: 44) {
                    Image(systemName: "record.circle").font(.system(size: 19, weight: .semibold)).foregroundStyle(.red)
                }
            }
        }
    }

    private var colours: some View {
        HStack(spacing: 10) {
            let keys = ["RedColour", "GreenColour", "YellowColour", "BlueColour"]
            let colors: [Color] = [.red, .green, .yellow, .blue]
            ForEach(0..<4, id: \.self) { i in
                KeyButton(key: keys[i], height: 34) {
                    Capsule().fill(colors[i]).frame(width: 28, height: 5)
                }
            }
        }
    }

    private var rockers: some View {
        HStack(spacing: 10) {
            rocker(up: "VolumeUp", down: "VolumeDown", upIcon: "plus", downIcon: "minus",
                   middle: store.muted ? "MUTED" : store.volume.map { "VOL \($0)" } ?? "VOL",
                   midIcon: "speaker.wave.2.fill")
            VStack(spacing: 10) {
                KeyButton(key: "WatchTV", height: 69) {
                    Text("TV").font(.system(size: 15, weight: .black))
                        .padding(.horizontal, 6).padding(.vertical, 2)
                        .background(RoundedRectangle(cornerRadius: 4).stroke(lineWidth: 2))
                }
                KeyButton("Mute", icon: "speaker.slash.fill", height: 69)
            }
            rocker(up: "ChannelStepUp", down: "ChannelStepDown", upIcon: "plus", downIcon: "minus",
                   middle: "CH", midIcon: "list.bullet.rectangle")
        }
    }

    private func rocker(up: String, down: String, upIcon: String, downIcon: String, middle: String, midIcon: String) -> some View {
        VStack(spacing: 0) {
            KeyButton(key: up, repeats: true, height: 56, fill: .clear, corner: 0) {
                Image(systemName: upIcon).font(.system(size: 20, weight: .bold))
            }
            VStack(spacing: 2) {
                Image(systemName: midIcon).font(.footnote)
                Text(middle).font(.caption2).monospacedDigit()
            }
            .foregroundStyle(.secondary)
            .frame(height: 36)
            KeyButton(key: down, repeats: true, height: 56, fill: .clear, corner: 0) {
                Image(systemName: downIcon).font(.system(size: 20, weight: .bold))
            }
        }
        .background(RoundedRectangle(cornerRadius: 22).fill(buttonFill))
        .clipShape(RoundedRectangle(cornerRadius: 22))
    }

    private var numbers: some View {
        let titles = ["1", "2", "3", "4", "5", "6", "7", "8", "9", "LIST", "0", "OPTIONS"]
        let keys = ["Digit1", "Digit2", "Digit3", "Digit4", "Digit5", "Digit6",
                    "Digit7", "Digit8", "Digit9", "Find", "Digit0", "Options"]
        return VStack(spacing: 10) {
            ForEach(0..<4, id: \.self) { r in
                HStack(spacing: 10) {
                    ForEach(0..<3, id: \.self) { c in
                        let i = r * 3 + c
                        KeyButton(key: keys[i], height: 52) {
                            Text(titles[i]).font(titles[i].count > 1 ? .caption.weight(.semibold) : .title2.weight(.medium))
                        }
                    }
                }
            }
        }
        .padding(.top, 4)
    }
}
