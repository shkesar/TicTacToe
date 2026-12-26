import SwiftUI
import UIKit
import ComposeApp

private final class MobileGameModel: ObservableObject, MobileGameObserver {
    let session: MobileGameSession
    @Published var snapshot: MobileGameSnapshot
    private var observerID: Int64 = 0

    init() {
        let session = MobileGameSession()
        self.session = session
        self.snapshot = session.snapshot
        self.observerID = session.addObserver(observer: self)
        #if DEBUG
        // e.g. SIMCTL_CHILD_TICTACTOE_VARIANT=ULTIMATE xcrun simctl launch booted github.shkesar.tictactoe
        if let variant = ProcessInfo.processInfo.environment["TICTACTOE_VARIANT"] {
            session.selectVariant(name: variant)
        }
        #endif
    }

    func onSnapshot(snapshot: MobileGameSnapshot) {
        DispatchQueue.main.async {
            self.snapshot = snapshot
        }
    }

    deinit {
        session.removeObserver(id: observerID)
        session.close()
    }

    func selectMode(_ mode: String) { session.selectMode(name: mode) }
    func selectVariant(_ variant: String) { session.selectVariant(name: variant) }
    func selectDifficulty(_ difficulty: String) { session.selectDifficulty(name: difficulty) }
    func setJoiningCode(_ code: String) { session.setJoiningCode(value: code) }
    func play(_ index: Int) { session.play(index: Int32(index)) }
    func toggleSound() { session.toggleSound() }
    func toggleHaptics() { session.toggleHaptics() }
    func resetScores() { session.resetScores() }
    func newRound() { session.doNewRound() }
    func resetStats() { session.resetStats() }
}

struct MobileGameView: View {
    @StateObject private var model = MobileGameModel()
    @State private var setupExpanded = false
    @State private var showingSettings = false
    @State private var showingStats = false
    @State private var statsVariant = "CLASSIC"
    @State private var confirmResetStats = false

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(spacing: 16) {
                    modePicker
                    setupDisclosure
                    if model.snapshot.mode == "ONLINE" {
                        OnlineRoomControls(model: model, snapshot: model.snapshot)
                    }
                    scoreRow
                    NativeGameBoard(snapshot: model.snapshot, onPlay: model.play)
                        .frame(maxWidth: 440)
                    Text(model.snapshot.status)
                        .accessibilityAddTraits(.updatesFrequently)
                        .font(.title3.weight(.bold))
                        .foregroundStyle(.primary)
                        .multilineTextAlignment(.center)
                    gameActions
                }
                .padding(.horizontal, 16)
                .padding(.vertical, 12)
                .frame(maxWidth: 520)
                .frame(maxWidth: .infinity)
            }
            .background(AnimatedGameBackground().ignoresSafeArea())
            .navigationTitle("Tic-Tac-Toe")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItemGroup(placement: .navigationBarTrailing) {
                    Button("Stats") { showingStats = true }
                    Button {
                        showingSettings = true
                    } label: {
                        Image(systemName: "gearshape")
                            .accessibilityLabel("Settings")
                    }
                }
            }
            .onChange(of: model.snapshot.status) { status in
                // Read turn changes and results aloud as they happen.
                UIAccessibility.post(notification: .announcement, argument: status)
            }
            .onChange(of: model.snapshot.hapticSequence) { _ in
                guard model.snapshot.hapticsEnabled else { return }
                let style: UIImpactFeedbackGenerator.FeedbackStyle =
                    model.snapshot.hapticKind == "win" ? .heavy : .light
                let generator = UIImpactFeedbackGenerator(style: style)
                generator.prepare()
                generator.impactOccurred()
            }
            .sheet(isPresented: $showingSettings) {
                GameSettingsView(model: model, snapshot: model.snapshot)
            }
            .sheet(isPresented: $showingStats) {
                GameStatsView(model: model, snapshot: model.snapshot, variant: $statsVariant)
            }
            .preferredColorScheme(.dark)
        }
        .navigationViewStyle(.stack)
    }

    private var modePicker: some View {
        Picker("Game mode", selection: Binding(
            get: { model.snapshot.mode },
            set: model.selectMode
        )) {
            Text("vs AI").tag("VS_AI")
            Text("2 Players").tag("TWO_PLAYER")
            if model.snapshot.firebaseConfigured {
                Text("Online").tag("ONLINE")
            }
        }
        .pickerStyle(.segmented)
        .accessibilityLabel("Game mode")
    }

    private var setupDisclosure: some View {
        DisclosureGroup(isExpanded: $setupExpanded) {
            VStack(alignment: .leading, spacing: 12) {
                Picker("Rules", selection: Binding(
                    get: { model.snapshot.variant },
                    set: model.selectVariant
                )) {
                    Text("Classic").tag("CLASSIC")
                    Text("Infinite").tag("INFINITE")
                    Text("Ultimate").tag("ULTIMATE")
                }
                .pickerStyle(.menu)

                if model.snapshot.mode == "VS_AI" {
                    Picker("Difficulty", selection: Binding(
                        get: { model.snapshot.difficulty },
                        set: model.selectDifficulty
                    )) {
                        Text("Easy").tag("EASY")
                        Text("Medium").tag("MEDIUM")
                        Text("Hard").tag("HARD")
                    }
                    .pickerStyle(.segmented)
                }
            }
            .padding(.top, 8)
        } label: {
            HStack {
                Label("Game setup", systemImage: "slider.horizontal.3")
                Spacer()
                Text(variantLabel(model.snapshot.variant))
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
            }
        }
        .padding(12)
        .background(Color.gameCard, in: RoundedRectangle(cornerRadius: 14))
    }

    private var scoreRow: some View {
        HStack(spacing: 8) {
            scoreCard(label: xLabel, value: model.snapshot.scoreX, color: .cyan)
            scoreCard(label: "Draws", value: model.snapshot.draws, color: .white)
            scoreCard(label: oLabel, value: model.snapshot.scoreO, color: .pink)
        }
    }

    private var xLabel: String {
        if model.snapshot.mode == "VS_AI" { return "You (X)" }
        if model.snapshot.mode == "ONLINE" && model.snapshot.onlinePlayer == "O" { return "Friend (X)" }
        return model.snapshot.mode == "ONLINE" ? "You (X)" : "Player X"
    }

    private var oLabel: String {
        if model.snapshot.mode == "VS_AI" { return "AI (O)" }
        if model.snapshot.mode == "ONLINE" && model.snapshot.onlinePlayer == "X" { return "Friend (O)" }
        return model.snapshot.mode == "ONLINE" ? "You (O)" : "Player O"
    }

    private func scoreCard(label: String, value: Int32, color: Color) -> some View {
        VStack(spacing: 5) {
            Text(label).font(.caption.weight(.semibold)).foregroundStyle(.secondary).lineLimit(1)
            Text("\(value)").font(.title.bold()).foregroundStyle(color)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 10)
        .background(Color.gameCard, in: RoundedRectangle(cornerRadius: 14))
    }

    @ViewBuilder
    private var gameActions: some View {
        HStack(spacing: 12) {
            if model.snapshot.mode != "ONLINE" || (model.snapshot.onlineReady && model.snapshot.isOver) {
                Button("New Round", action: model.newRound)
                    .buttonStyle(.borderedProminent)
                    .tint(.purple)
            }
            if model.snapshot.mode != "ONLINE" {
                Button("Reset Score", action: model.resetScores)
                    .buttonStyle(.bordered)
            }
        }
    }
}

private struct OnlineRoomControls: View {
    @ObservedObject var model: MobileGameModel
    let snapshot: MobileGameSnapshot

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            if !snapshot.firebaseConfigured {
                Text("Online play isn't available.")
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            } else if snapshot.roomCode.isEmpty {
                Button(action: model.session.createRoom) {
                    Label("Create room", systemImage: "person.2.badge.plus")
                        .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .disabled(snapshot.onlineBusy)

                HStack {
                    TextField("8-character room code", text: Binding(
                        get: { model.snapshot.joiningCode },
                        set: model.setJoiningCode
                    ))
                    .textInputAutocapitalization(.characters)
                    .autocorrectionDisabled()
                    .textFieldStyle(.roundedBorder)
                    Button("Join", action: model.session.joinRoom)
                        .buttonStyle(.bordered)
                        .disabled(snapshot.onlineBusy || snapshot.joiningCode.count != 8)
                }
                if snapshot.onlineBusy { ProgressView("Connecting…") }
            } else {
                Text("Room \(snapshot.roomCode) · You are \(snapshot.onlinePlayer)")
                    .font(.headline)
                Label(
                    snapshot.roomGuestConnected ? "Friend connected" : "Waiting for a friend",
                    systemImage: snapshot.roomGuestConnected ? "person.2.fill" : "clock"
                )
                .font(.subheadline)
                .foregroundStyle(.secondary)
                HStack {
                    Button("Copy code") {
                        UIPasteboard.general.string = snapshot.roomCode
                    }
                    .buttonStyle(.bordered)
                    Button("Leave room", action: model.session.leaveRoom)
                        .buttonStyle(.bordered)
                }
            }
            if !snapshot.onlineError.isEmpty {
                Text(snapshot.onlineError).font(.footnote).foregroundStyle(.pink)
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(Color.gameCard, in: RoundedRectangle(cornerRadius: 14))
    }
}

private struct NativeGameBoard: View {
    let snapshot: MobileGameSnapshot
    let onPlay: (Int) -> Void

    var body: some View {
        if snapshot.variant == "ULTIMATE" {
            ultimateBoard
        } else {
            singleBoard
        }
    }

    private var singleBoard: some View {
        LazyVGrid(columns: Array(repeating: GridItem(.flexible(), spacing: 10), count: 3), spacing: 10) {
            ForEach(0..<9, id: \.self) { index in
                cell(index: index, last: false)
                    .aspectRatio(1, contentMode: .fit)
            }
        }
    }

    /// Nine small boards. Sizes come from the measured width: nested lazy grids
    /// collapse to tiny boards on a phone, so this lays out fixed-size stacks instead.
    private var ultimateBoard: some View {
        GeometryReader { geometry in
            let side = min(geometry.size.width, geometry.size.height)
            let boardGap: CGFloat = 6
            let boardPadding: CGFloat = 4
            let cellGap: CGFloat = 2
            let boardSide = (side - boardGap * 2) / 3
            let cellSide = (boardSide - boardPadding * 2 - cellGap * 2) / 3

            VStack(spacing: boardGap) {
                ForEach(0..<3, id: \.self) { boardRow in
                    HStack(spacing: boardGap) {
                        ForEach(0..<3, id: \.self) { boardColumn in
                            miniBoard(boardRow * 3 + boardColumn, cellSide: cellSide, cellGap: cellGap, padding: boardPadding)
                                .frame(width: boardSide, height: boardSide)
                        }
                    }
                }
            }
            .frame(width: side, height: side)
        }
        .aspectRatio(1, contentMode: .fit)
    }

    private func miniBoard(_ board: Int, cellSide: CGFloat, cellGap: CGFloat, padding: CGFloat) -> some View {
        let owner = snapshot.boardOwnerAt(index: Int32(board))
        let active = boardIsActive(board)
        let winning = snapshot.isWinningIndex(index: Int32(board))
        let accent = markColor(snapshot.currentPlayer)

        return ZStack {
            VStack(spacing: cellGap) {
                ForEach(0..<3, id: \.self) { row in
                    HStack(spacing: cellGap) {
                        ForEach(0..<3, id: \.self) { column in
                            let index = board * 9 + row * 3 + column
                            cell(index: index, last: snapshot.lastCell == index)
                                .frame(width: cellSide, height: cellSide)
                        }
                    }
                }
            }
            // A won or full board can't be played, like the Compose board.
            .opacity(owner != nil || !boardIsOpen(board) ? 0.3 : 1)
            if let owner {
                Text(owner)
                    .font(.system(size: cellSide * 2.2, weight: .black, design: .rounded))
                    .foregroundStyle(markColor(owner).opacity(0.85))
                    .allowsHitTesting(false)
            }
        }
        .padding(padding)
        .background(winning ? Color.gameWin : Color.gameCard, in: RoundedRectangle(cornerRadius: 10))
        .overlay {
            RoundedRectangle(cornerRadius: 10)
                .stroke(
                    winning ? Color.yellow : (active ? accent.opacity(0.85) : Color.white.opacity(0.1)),
                    lineWidth: winning || active ? 2 : 1
                )
        }
        .opacity(winning || snapshot.winningLine.isEmpty ? 1 : 0.4)
    }

    private func cell(index: Int, last: Bool) -> some View {
        let player = snapshot.cellAt(index: Int32(index))
        let ultimate = snapshot.variant == "ULTIMATE"
        // In Ultimate the winning line lists small boards, which miniBoard highlights.
        let winning = !ultimate && snapshot.isWinningIndex(index: Int32(index))
        let legal = snapshot.isLegalMove(index: Int32(index))
        let dimmed = !ultimate && !snapshot.winningLine.isEmpty && !winning

        return Button {
            onPlay(index)
        } label: {
            ZStack {
                RoundedRectangle(cornerRadius: snapshot.variant == "ULTIMATE" ? 5 : 16)
                    .fill(winning ? Color.gameWin : Color.gameTile)
                if let player {
                    Text(player)
                        .font(.system(size: ultimate ? 18 : 54, weight: .black, design: .rounded))
                        .minimumScaleFactor(0.5)
                        .foregroundStyle(markColor(player))
                        .opacity(index == Int(snapshot.vanishingCell) ? 0.4 : 1)
                        .scaleEffect(winning ? 1.05 : 1)
                }
            }
            .overlay {
                RoundedRectangle(cornerRadius: snapshot.variant == "ULTIMATE" ? 5 : 16)
                    .stroke(
                        winning ? Color.yellow : (last && player != nil ? markColor(player!) : Color.white.opacity(0.1)),
                        lineWidth: winning || last ? 2 : 1
                    )
            }
        }
        .buttonStyle(.plain)
        .accessibilityLabel(cellLabel(index: index, player: player))
        .disabled(!legal)
        .opacity(dimmed ? 0.35 : 1)
        .animation(.easeInOut(duration: 0.2), value: player)
    }

    /// What VoiceOver says for a cell, e.g. "Board 4, Row 2, column 3, X". Matches cellLabel() in GameBoard.kt.
    private func cellLabel(index: Int, player: String?) -> String {
        let ultimate = snapshot.variant == "ULTIMATE"
        let cell = ultimate ? index % 9 : index
        var label = "Row \(cell / 3 + 1), column \(cell % 3 + 1), \(player ?? "empty")"
        if ultimate { label = "Board \(index / 9 + 1), " + label }
        if !ultimate && index == Int(snapshot.vanishingCell) { label += ", disappears on your next move" }
        return label
    }

    /// A small board is open while it has an empty cell and no owner.
    private func boardIsOpen(_ board: Int) -> Bool {
        snapshot.boardOwnerAt(index: Int32(board)) == nil &&
            (0..<9).contains { snapshot.cellAt(index: Int32(board * 9 + $0)) == nil }
    }

    private func boardIsActive(_ board: Int) -> Bool {
        (0..<9).contains { snapshot.isLegalMove(index: Int32(board * 9 + $0)) }
    }
}

/// SwiftUI counterpart of the shared Compose background (GameBackground.kt); keep the two in step.
private struct AnimatedGameBackground: View {
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [Color.gameTop, Color.gameMiddle, Color.gameBottom],
                startPoint: .top,
                endPoint: .bottom
            )
            // The motion is slow, so 30 fps is plenty.
            TimelineView(.animation(minimumInterval: 1.0 / 30.0, paused: reduceMotion)) { timeline in
                let time = reduceMotion ? 0 : timeline.date.timeIntervalSinceReferenceDate
                Canvas { context, size in
                    draw(
                        in: context,
                        size: size,
                        // Side to side over 18 s each way, and a glow pulse over 5.2 s each way.
                        drift: CGFloat(sin(time * .pi / 18)),
                        glow: 0.86 - 0.14 * cos(time * .pi / 5.2)
                    )
                }
            }
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private func draw(in context: GraphicsContext, size: CGSize, drift: CGFloat, glow: Double) {
        let minDimension = min(size.width, size.height)
        let driftX = drift * size.width * 0.045

        func circle(_ center: CGPoint, _ radius: CGFloat) -> Path {
            Path(ellipseIn: CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2))
        }

        func drawGlow(_ colors: [Color], at center: CGPoint) {
            let radius = minDimension * 0.72
            context.fill(
                circle(center, radius),
                with: .radialGradient(Gradient(colors: colors), center: center, startRadius: 0, endRadius: radius)
            )
        }
        drawGlow(
            [.neonCyan.opacity(0.14 * glow), .neonCyan.opacity(0.035), .neonCyan.opacity(0)],
            at: CGPoint(x: size.width * 0.08 + driftX, y: size.height * 0.2)
        )
        drawGlow(
            [.neonMagenta.opacity(0.11 * glow), .neonPurple.opacity(0.035), .neonPurple.opacity(0)],
            at: CGPoint(x: size.width * 0.92 - driftX, y: size.height * 0.78)
        )

        // A ghost board partly off the bottom-right corner.
        let side = minDimension * 0.42
        let board = CGRect(
            x: size.width - side * 0.76 + driftX,
            y: size.height - side * 0.82,
            width: side,
            height: side
        )
        var grid = Path(roundedRect: board, cornerRadius: side * 0.08)
        for division in 1...2 {
            let offset = side * CGFloat(division) / 3
            grid.move(to: CGPoint(x: board.minX + offset, y: board.minY))
            grid.addLine(to: CGPoint(x: board.minX + offset, y: board.maxY))
            grid.move(to: CGPoint(x: board.minX, y: board.minY + offset))
            grid.addLine(to: CGPoint(x: board.maxX, y: board.minY + offset))
        }
        context.stroke(grid, with: .color(.neonCyan.opacity(0.055)), lineWidth: 2)

        let half = side * 0.09
        let markStyle = StrokeStyle(lineWidth: side * 0.18 * 0.12, lineCap: .round)
        for fraction in [1.0 / 6, 5.0 / 6] {
            let center = CGPoint(x: board.minX + side * fraction, y: board.minY + side * fraction)
            var cross = Path()
            cross.move(to: CGPoint(x: center.x - half, y: center.y - half))
            cross.addLine(to: CGPoint(x: center.x + half, y: center.y + half))
            cross.move(to: CGPoint(x: center.x + half, y: center.y - half))
            cross.addLine(to: CGPoint(x: center.x - half, y: center.y + half))
            context.stroke(cross, with: .color(.neonCyan.opacity(0.07)), style: markStyle)
        }
        context.stroke(
            circle(CGPoint(x: board.midX, y: board.midY), half),
            with: .color(.neonMagenta.opacity(0.07)),
            style: markStyle
        )

        let spacing: CGFloat = 52
        for column in 0...Int(size.width / spacing) {
            for row in 0...Int(size.height / spacing) {
                let center = CGPoint(
                    x: (CGFloat(column) + 0.5) * spacing,
                    y: (CGFloat(row) + 0.5) * spacing + drift * 2
                )
                let color: Color = (column + row).isMultiple(of: 2)
                    ? .neonCyan.opacity(0.035)
                    : .neonMagenta.opacity(0.028)
                context.fill(circle(center, 1.2), with: .color(color))
            }
        }
    }
}

private struct GameSettingsView: View {
    @ObservedObject var model: MobileGameModel
    let snapshot: MobileGameSnapshot
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        NavigationView {
            Form {
                Toggle("Sound effects", isOn: Binding(
                    get: { model.snapshot.soundEnabled },
                    set: { _ in model.toggleSound() }
                ))
                if snapshot.hapticsAvailable {
                    Toggle("Haptic feedback", isOn: Binding(
                        get: { model.snapshot.hapticsEnabled },
                        set: { _ in model.toggleHaptics() }
                    ))
                }
                if let privacyPolicy = URL(string: FirebaseConfigKt.PRIVACY_POLICY_URL) {
                    Section {
                        Link("Privacy Policy", destination: privacyPolicy)
                    }
                }
            }
            .navigationTitle("Settings")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
        }
        .preferredColorScheme(.dark)
    }
}

private struct GameStatsView: View {
    @ObservedObject var model: MobileGameModel
    let snapshot: MobileGameSnapshot
    @Binding var variant: String
    @Environment(\.dismiss) private var dismiss
    @State private var confirmReset = false

    private var rows: [MobileStatsRow] {
        (0..<Int(snapshot.statsRowCount)).compactMap {
            snapshot.statsRowAt(index: Int32($0))
        }.filter { $0.variant == variant }
    }

    var body: some View {
        NavigationView {
            Form {
                Picker("Rules", selection: $variant) {
                    Text("Classic").tag("CLASSIC")
                    Text("Infinite").tag("INFINITE")
                    Text("Ultimate").tag("ULTIMATE")
                }
                Section("vs AI") {
                    ForEach(rows.filter { $0.category == "VS_AI" }, id: \.difficulty) { row in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(difficultyLabel(row.difficulty)).font(.headline)
                            Text("\(row.wins) wins · \(row.losses) losses · \(row.draws) draws")
                                .font(.subheadline).foregroundStyle(.secondary)
                            Text("Win rate \(row.winPercent < 0 ? "—" : "\(row.winPercent)%") · Streak \(row.streak) · Best \(row.bestStreak)")
                                .font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }
                Section("2 Players") {
                    if let row = rows.first(where: { $0.category == "TWO_PLAYER" }) {
                        Text("\(row.wins) X wins · \(row.draws) draws · \(row.losses) O wins")
                    }
                }
                Section {
                    Button("Reset all statistics", role: .destructive) {
                        confirmReset = true
                    }
                }
            }
            .navigationTitle("Statistics")
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                }
            }
            .confirmationDialog("Reset all statistics?", isPresented: $confirmReset) {
                Button("Reset statistics", role: .destructive) { model.resetStats() }
                Button("Cancel", role: .cancel) {}
            }
        }
        .preferredColorScheme(.dark)
    }
}

private func markColor(_ player: String) -> Color {
    player == "X" ? .cyan : .pink
}

private func variantLabel(_ variant: String) -> String {
    switch variant {
    case "INFINITE": return "Infinite"
    case "ULTIMATE": return "Ultimate"
    default: return "Classic"
    }
}

private func difficultyLabel(_ difficulty: String) -> String {
    switch difficulty {
    case "EASY": return "Easy"
    case "HARD": return "Hard"
    default: return "Medium"
    }
}

private extension Color {
    static let neonCyan = Color(red: 0, green: 0.96, blue: 1)
    static let neonMagenta = Color(red: 1, green: 0.18, blue: 0.59)
    static let neonPurple = Color(red: 0.48, green: 0.18, blue: 0.97)
    static let gameTop = Color(red: 0.06, green: 0.05, blue: 0.16)
    static let gameMiddle = Color(red: 0.10, green: 0.10, blue: 0.18)
    static let gameBottom = Color(red: 0.08, green: 0.13, blue: 0.24)
    static let gameCard = Color(red: 0.11, green: 0.12, blue: 0.24)
    static let gameTile = Color(red: 0.10, green: 0.14, blue: 0.27)
    static let gameWin = Color(red: 0.16, green: 0.21, blue: 0.37)
}
