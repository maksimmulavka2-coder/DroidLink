import SwiftUI
import PhotosUI
import UniformTypeIdentifiers
import Network
import AVFoundation
import Combine
import Photos

@main
struct DroidLinkApp: App {
    var body: some Scene { WindowGroup { ContentView() } }
}

struct DiscoveredDevice: Identifiable {
    let id: String
    let name: String
    let endpoint: NWEndpoint
}

struct ContentView: View {
    @State private var devices: [DiscoveredDevice] = []
    @State private var selectedDevice: DiscoveredDevice?
    @State private var pickerPresented = false
    @State private var videoPickerPresented = false
    @State private var status = "Ищем устройства DroidLink в этой Wi-Fi сети…"
    @State private var busy = false
    @State private var browser: NWBrowser?
    @State private var chatMessages: [String] = []
    @State private var chatDraft = ""
    @State private var manualAddress = ""
    @State private var musicPickerPresented = false
    @State private var musicPlayer: AVAudioPlayer?
    @State private var musicLevel: CGFloat = 0
    @State private var scopedMusicURL: URL?
    @State private var musicTitle = "Музыка не выбрана"
    @State private var musicStatus = "Выбери аудиофайл"
    @State private var musicPlaying = false
    @State private var pollTask: Task<Void, Never>?
    @State private var receivedPhotoStatus = "Фото от Vivo появятся здесь"
    @State private var fpsTestResult = "Тест ещё не запускался"
    @State private var fpsTesting = false
    @State private var connectionCheckID: String?

    var body: some View {
        ScrollViewReader { proxy in
        ZStack {
            ZStack { Color(red: 0.025, green: 0.055, blue: 0.105); RadialGradient(colors: [Color.cyan.opacity(0.24), .clear], center: .topLeading, startRadius: 12, endRadius: 520); LinearGradient(colors: [Color.white.opacity(0.07), .clear, Color.blue.opacity(0.08)], startPoint: .topLeading, endPoint: .bottomTrailing) }.ignoresSafeArea()
            ScrollView(.vertical) {
            VStack(spacing: 18) {
                Color.clear.frame(height: 1).id("home-section")
                Image(systemName: "iphone.and.arrow.forward")
                    .font(.system(size: 46)).foregroundColor(.cyan)
                Text("DroidLink").font(.largeTitle.bold()).foregroundColor(.white)
                Text("Нативная связь iPhone ↔ Android")
                    .foregroundColor(.gray)

                HStack {
                    Circle().fill(devices.isEmpty ? Color.orange : Color.green).frame(width: 9, height: 9)
                    Text(devices.isEmpty ? "Поиск устройств…" : "Найдено устройств: \(devices.count)")
                        .font(.subheadline).foregroundColor(.white.opacity(0.8))
                    Spacer()
                    Button { startDiscovery() } label: {
                        Image(systemName: "arrow.clockwise").foregroundColor(.cyan)
                    }
                    .disabled(busy)
                }
                .padding(.horizontal, 4)
                Text(status).font(.caption).foregroundColor(status.localizedCaseInsensitiveContains("подключ") ? .green : .white.opacity(0.72))
                    .frame(maxWidth: .infinity, alignment: .leading)

                VStack(alignment: .leading, spacing: 10) {
                    Text("ПОДКЛЮЧЕНИЕ ПО АДРЕСУ").font(.caption.bold()).foregroundColor(.cyan)
                    Text("Если автопоиск не сработал, введи IP, который показывает Vivo. Порт уже настроен.")
                        .font(.footnote).foregroundColor(.gray)
                    HStack {
                        TextField("Например, 192.168.43.1", text: $manualAddress)
                            .textInputAutocapitalization(.never)
                            .autocorrectionDisabled()
                            .keyboardType(.numbersAndPunctuation)
                            .textFieldStyle(.roundedBorder)
                        Button("Подключить") { connectManually() }
                            .font(.subheadline.bold())
                            .padding(.horizontal, 13).padding(.vertical, 10)
                            .background(Color.cyan, in: RoundedRectangle(cornerRadius: 12))
                            .foregroundColor(.black)
                    }
                }
                .padding(14)
                .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 20))
                .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.2), lineWidth: 1))

                if devices.isEmpty {
                    VStack(spacing: 10) {
                        Image(systemName: "wifi.slash").font(.system(size: 30)).foregroundColor(.gray)
                        Text("Vivo пока не найден").font(.headline).foregroundColor(.white)
                        Text("На Vivo открой DroidLink и нажми «Включить обнаружение». Оба телефона должны быть в одной Wi‑Fi сети.")
                            .font(.footnote).multilineTextAlignment(.center)
                            .foregroundColor(.gray)
                    }
                    .frame(maxWidth: .infinity).padding(22)
                    .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 28)).overlay(RoundedRectangle(cornerRadius: 24).stroke(Color.white.opacity(0.24), lineWidth: 1)).shadow(color: .cyan.opacity(0.10), radius: 24, y: 10)
                } else {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("УСТРОЙСТВА РЯДОМ").font(.caption.bold()).foregroundColor(.cyan)
                        ForEach(devices) { device in
                            Button {
                                verifyDeviceConnection(device)
                            } label: {
                                HStack(spacing: 12) {
                                    Image(systemName: "iphone.gen3").font(.title2).foregroundColor(.cyan)
                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(device.name).font(.headline).foregroundColor(.white)
                                        Text("DroidLink • Wi‑Fi").font(.caption).foregroundColor(.gray)
                                    }
                                    Spacer()
                                    if selectedDevice?.id == device.id {
                                        Image(systemName: "checkmark.circle.fill").foregroundColor(.green)
                                    }
                                }
                                .padding(14).background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 18)).overlay(RoundedRectangle(cornerRadius: 18).stroke(Color.white.opacity(0.20), lineWidth: 1))
                            }
                        }
                    }
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("ЧАТ С ANDROID").font(.caption.bold()).foregroundColor(.cyan)
                    ScrollView {
                        VStack(alignment: .leading, spacing: 8) {
                            if chatMessages.isEmpty {
                                Text("Здесь появятся сообщения с Vivo.").foregroundColor(.gray)
                            }
                            ForEach(Array(chatMessages.suffix(40).enumerated()), id: \.offset) { _, message in
                                Text(message).foregroundColor(.white).frame(maxWidth: .infinity, alignment: .leading)
                                    .padding(10).background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 14)).overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.white.opacity(0.16), lineWidth: 1))
                            }
                        }
                    }.frame(maxHeight: 180)
                    HStack {
                        TextField("Сообщение…", text: $chatDraft).textFieldStyle(.roundedBorder)
                        Button { sendChat() } label: {
                            Image(systemName: "paperplane.fill").padding(11)
                                .background(LinearGradient(colors: [Color.white.opacity(0.72), Color.cyan], startPoint: .topLeading, endPoint: .bottomTrailing)).foregroundColor(.black).clipShape(RoundedRectangle(cornerRadius: 14)).overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.white.opacity(0.48), lineWidth: 1))
                        }.disabled(selectedDevice == nil || chatDraft.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                }
                 .padding(14).background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 24)).overlay(RoundedRectangle(cornerRadius: 24).stroke(LinearGradient(colors: [Color.white.opacity(0.36), Color.cyan.opacity(0.14), Color.white.opacity(0.08)], startPoint: .topLeading, endPoint: .bottomTrailing), lineWidth: 1)).shadow(color: .black.opacity(0.24), radius: 24, y: 12)
                .id("chat-section")

                Button { pickerPresented = true } label: {
                    Label("Отправить фото на Vivo", systemImage: "paperplane.fill")
                        .frame(maxWidth: .infinity).padding()
                        .background(selectedDevice == nil || busy ? Color.gray : Color.cyan)
                        .foregroundColor(.black).cornerRadius(14)
                }
                .disabled(selectedDevice == nil || busy)
                Button { videoPickerPresented = true } label: {
                    Label("Отправить видео на Vivo", systemImage: "video")
                        .frame(maxWidth: .infinity).padding()
                        .background(selectedDevice == nil || busy ? Color.gray : Color.white.opacity(0.18))
                        .foregroundColor(.white).cornerRadius(14)
                }
                .disabled(selectedDevice == nil || busy)
                .id("photo-section")
                Text(receivedPhotoStatus).font(.caption).foregroundColor(.cyan)
                VStack(alignment: .leading, spacing: 10) {
                    Label("ТЕСТ СВЯЗИ И FPS", systemImage: "speedometer").font(.caption.bold()).foregroundColor(.cyan)
                    HStack {
                        Text("Экран iPhone: \(UIScreen.main.maximumFramesPerSecond) Гц").font(.footnote).foregroundColor(.white)
                        Spacer()
                        Text("Экран Vivo: смотри на Android").font(.caption2).foregroundColor(.gray)
                    }
                    Button { Task { await runFrameBenchmark() } } label: {
                        HStack {
                            if fpsTesting { ProgressView().tint(.black) }
                            Text(fpsTesting ? "Измеряем…" : "Проверить FPS передачи")
                        }.frame(maxWidth: .infinity).padding()
                            .background(fpsTesting || selectedDevice == nil ? Color.gray : Color.cyan, in: RoundedRectangle(cornerRadius: 14))
                            .foregroundColor(.black)
                    }.disabled(fpsTesting || selectedDevice == nil || busy)
                    Text(fpsTestResult).font(.footnote).foregroundColor(.white.opacity(0.8))
                    Text("Тест передаёт короткие контрольные кадры и измеряет успешные обмены в секунду, а не зеркалирование экрана.")
                        .font(.caption2).foregroundColor(.gray)
                }
                .padding(14).background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 20))
                .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.18), lineWidth: 1))

                VStack(alignment: .leading, spacing: 12) {
                    Label("МУЗЫКА", systemImage: "music.note").font(.caption.bold()).foregroundColor(.cyan)
                    Text(musicTitle).font(.headline).foregroundColor(.white).lineLimit(1)
                    HStack {
                        Button { musicPickerPresented = true } label: {
                            Label("Выбрать трек", systemImage: "folder").frame(maxWidth: .infinity).padding()
                                .background(Color.cyan, in: RoundedRectangle(cornerRadius: 14)).foregroundColor(.black)
                        }
                        Button { toggleMusicPlayback() } label: {
                            Label(musicPlaying ? "Пауза" : "Играть", systemImage: musicPlaying ? "pause.fill" : "play.fill")
                                .frame(maxWidth: .infinity).padding().background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 14)).foregroundColor(.white)
                        }
                    }
                    HStack(spacing: 5) {
                        ForEach(0..<24, id: \.self) { i in
                            let variation = abs(sin(CGFloat(i) * 0.73))
                            Capsule().fill(Color.cyan.opacity(musicPlaying ? 0.95 : 0.25)).frame(maxWidth: .infinity)
                                .frame(height: max(4, 5 + musicLevel * (12 + variation * 24)))
                        }
                    }.frame(height: 32)
                    Text(musicStatus).font(.footnote).foregroundColor(.gray)
                    Text("Один трек на iPhone и Vivo • эквалайзер реагирует на звук.").font(.caption2).foregroundColor(.gray)
                }
                .padding(16).background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 24))
                .overlay(RoundedRectangle(cornerRadius: 24).stroke(Color.white.opacity(0.22), lineWidth: 1))
                .id("music-section")

                Text(status).font(.footnote).foregroundColor(.white.opacity(0.85))
                    .multilineTextAlignment(.center)
                Spacer()
                Text("Передача идёт напрямую через TCP. Браузер не используется.")
                    .font(.caption2).foregroundColor(.gray).multilineTextAlignment(.center)
            }
            .padding(22)
            }
            .safeAreaInset(edge: .bottom) {
                GlassDock(onSelect: { index in
                    let ids = ["home-section", "chat-section", "photo-section", "music-section"]
                    withAnimation(.easeInOut(duration: 0.25)) { proxy.scrollTo(ids[index], anchor: .center) }
                })
            }
        }
        .onAppear {
            loadChatHistory()
            startDiscovery()
            pollTask = Task { await pollLoop() }
        }
        .onChange(of: chatMessages) { _ in saveChatHistory() }
        .onDisappear {
            browser?.cancel()
            browser = nil
            pollTask?.cancel()
        }
        .sheet(isPresented: $pickerPresented) {
            PhotoPicker { images in
                Task { await send(files: images) }
            }
        }
        .fileImporter(isPresented: $videoPickerPresented, allowedContentTypes: [.movie, .mpeg4Movie, .quickTimeMovie], allowsMultipleSelection: false) { result in
            switch result {
            case .success(let urls):
                guard let url = urls.first else { return }
                let access = url.startAccessingSecurityScopedResource()
                defer { if access { url.stopAccessingSecurityScopedResource() } }
                do {
                    let attributes = try FileManager.default.attributesOfItem(atPath: url.path)
                    let size = (attributes[.size] as? NSNumber)?.int64Value ?? 0
                    guard size > 0 && size <= Int64(100 * 1024 * 1024) else {
                        status = "Видео должно быть меньше 100 МБ."
                        return
                    }
                    let data = try Data(contentsOf: url)
                    Task { await send(files: [(url.lastPathComponent, data)]) }
                } catch {
                    status = "Не удалось прочитать видео: " + error.localizedDescription
                }
            case .failure(let error):
                status = "Не удалось выбрать видео: " + error.localizedDescription
            }
        }
        .fileImporter(isPresented: $musicPickerPresented, allowedContentTypes: [.audio], allowsMultipleSelection: false) { result in
            switch result {
            case .success(let urls):
                guard let url = urls.first else { return }
                scopedMusicURL?.stopAccessingSecurityScopedResource()
                _ = url.startAccessingSecurityScopedResource()
                scopedMusicURL = url
                do {
                    let data = try Data(contentsOf: url)
                    guard data.count > 0 && data.count <= 100 * 1024 * 1024 else {
                        musicStatus = "Размер трека должен быть до 100 МБ."
                        return
                    }
                    musicPlayer?.stop()
                    let player = try AVAudioPlayer(data: data)
                    player.isMeteringEnabled = true
                    player.prepareToPlay()
                    musicPlayer = player
                    musicTitle = url.lastPathComponent
                    musicStatus = "Передаём трек на Vivo…"
                    Task {
                        let sent = await send(files: [(url.lastPathComponent, data)])
                        if sent {
                            await sendMusicCommand(action: 1, filename: url.lastPathComponent, positionMs: 0)
                            await MainActor.run {
                                player.play()
                                musicPlaying = true
                                musicStatus = "Синхронное воспроизведение"
                            }
                        } else {
                            await MainActor.run { musicStatus = "Не удалось передать трек на Vivo" }
                        }
                    }
                } catch {
                    musicStatus = "Не удалось открыть музыку: " + error.localizedDescription
                }
            case .failure(let error):
                musicStatus = "Не удалось открыть трек: " + error.localizedDescription
            }
        }
        .onReceive(Timer.publish(every: 0.08, on: .main, in: .common).autoconnect()) { _ in
            guard let player = musicPlayer, player.isPlaying else { musicLevel = 0; return }
            player.updateMeters()
            let db = CGFloat(player.averagePower(forChannel: 0))
            musicLevel = max(0, min(1, (db + 55) / 55))
        }
        .onDisappear { scopedMusicURL?.stopAccessingSecurityScopedResource() }
        }
    }

    private func loadChatHistory() {
        guard let data = UserDefaults.standard.data(forKey: "droidlink.chat.history"),
              let saved = try? JSONDecoder().decode([String].self, from: data) else { return }
        chatMessages = Array(saved.suffix(500))
    }

    private func saveChatHistory() {
        let saved = Array(chatMessages.suffix(500))
        if let data = try? JSONEncoder().encode(saved) {
            UserDefaults.standard.set(data, forKey: "droidlink.chat.history")
        }
    }

    private func toggleMusicPlayback() {
        guard let player = musicPlayer else {
            musicStatus = "Сначала выбери аудиофайл"
            return
        }
        if musicPlaying {
            let position = Int64(player.currentTime * 1000)
            player.pause()
            musicPlaying = false
            musicStatus = "Пауза"
            Task { await sendMusicCommand(action: 2, filename: musicTitle, positionMs: position) }
        } else {
            let position = Int64(player.currentTime * 1000)
            Task { await sendMusicCommand(action: 1, filename: musicTitle, positionMs: position) }
            player.play()
            musicPlaying = true
            musicStatus = "Синхронное воспроизведение"
        }
    }

    private func connectManually() {
        let host = manualAddress.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let address = IPv4Address(host) else {
            status = "Проверь IP-адрес. Нужен формат вроде 192.168.43.1"
            return
        }
        let endpoint = NWEndpoint.hostPort(host: .ipv4(address), port: 8765)
        verifyDeviceConnection(DiscoveredDevice(id: "manual-\(host)", name: "Vivo (\(host))", endpoint: endpoint))
    }

    private func verifyDeviceConnection(_ device: DiscoveredDevice) {
        guard connectionCheckID != device.id else { return }
        connectionCheckID = device.id
        status = "Проверяю связь с \(device.name)…"
        Task {
            let connection = NWConnection(to: device.endpoint, using: .tcp)
            do {
                try await startConnection(connection)
                var packet = Data()
                packet.appendBE(Int32(bitPattern: 0x444C4E4B))
                packet.appendBE(Int32(8))
                try await sendData(packet, on: connection)
                let reply = try await receiveExact(4, on: connection)
                connection.cancel()
                guard reply.readInt32BE() == 0x4F4B4159 else {
                    throw NSError(domain: "DroidLink", code: 8, userInfo: [NSLocalizedDescriptionKey: "Vivo не подтвердил подключение"])
                }
                await MainActor.run {
                    selectedDevice = device
                    connectionCheckID = nil
                    status = "Подключено к \(device.name). Передача фото и чата доступна."
                }
            } catch {
                connection.cancel()
                await MainActor.run {
                    connectionCheckID = nil
                    if selectedDevice?.id == device.id { selectedDevice = nil }
                    status = "Нет связи с \(device.name): \(error.localizedDescription)"
                }
            }
        }
    }

    private func startDiscovery() {
        browser?.cancel()
        devices = []
        status = "Ищем устройства DroidLink…"
        let params = NWParameters.tcp
        let newBrowser = NWBrowser(for: .bonjour(type: "_droidlink._tcp", domain: nil), using: params)
        newBrowser.browseResultsChangedHandler = { results, _ in
            let found = results.compactMap { result -> DiscoveredDevice? in
                guard case let .service(name, _, _, _) = result.endpoint else { return nil }
                return DiscoveredDevice(id: name, name: name, endpoint: result.endpoint)
            }
            DispatchQueue.main.async {
                self.devices = found
                if found.isEmpty {
                    self.selectedDevice = nil
                    self.status = "Устройства не найдены. Проверь Wi‑Fi и сервер на Vivo."
                } else if self.selectedDevice == nil || !found.contains(where: { $0.id == self.selectedDevice?.id }) {
                    self.verifyDeviceConnection(found[0])
                }
            }
        }
        newBrowser.stateUpdateHandler = { state in
            if case let .failed(error) = state {
                DispatchQueue.main.async { self.status = "Ошибка поиска: \(error.localizedDescription)" }
            }
        }
        browser = newBrowser
        newBrowser.start(queue: .main)
    }

    @MainActor
    private func send(files: [(String, Data)]) async -> Bool {
        guard let device = selectedDevice else {
            status = "Сначала выбери Android-устройство."
            return false
        }
        guard !files.isEmpty else {
            status = "Файлы не выбраны."
            return false
        }
        busy = true
        defer { busy = false }

        let connection = NWConnection(to: device.endpoint, using: .tcp)
        do {
            try await startConnection(connection)
            var header = Data()
            header.appendBE(Int32(bitPattern: 0x444C4E4B))
            header.appendBE(Int32(1))
            header.appendBE(Int32(files.count))
            try await sendData(header, on: connection)

            for (index, item) in files.enumerated() {
                let nameData = Data(item.0.utf8)
                var metadata = Data()
                metadata.appendBE(Int32(nameData.count))
                metadata.append(nameData)
                metadata.appendBE(Int64(item.1.count))
                try await sendData(metadata, on: connection)
                try await sendData(item.1, on: connection)
                status = "Отправлено \(index + 1) из \(files.count): \(item.0)"
            }

            let reply = try await receiveData(on: connection)
            guard reply.count == 4, reply.readInt32BE() == 0x4F4B4159 else {
                throw NSError(domain: "DroidLink", code: 2,
                              userInfo: [NSLocalizedDescriptionKey: "Android не подтвердил передачу."])
            }
            status = "Готово! Файлы переданы на \(device.name)."
            connection.cancel()
            return true
        } catch {
            connection.cancel()
            status = "Не удалось передать файлы: \(error.localizedDescription)"
            return false
        }
    }


    private func sendMusicCommand(action: Int, filename: String, positionMs: Int64) async {
        guard let device = selectedDevice else { return }
        let name = Data(filename.utf8)
        guard !name.isEmpty && name.count <= 1024 else { return }
        let connection = NWConnection(to: device.endpoint, using: .tcp)
        do {
            try await startConnection(connection)
            var packet = Data()
            packet.appendBE(Int32(bitPattern: 0x444C4E4B))
            packet.appendBE(Int32(4))
            packet.appendBE(Int32(action))
            packet.appendBE(Int32(name.count))
            packet.append(name)
            packet.appendBE(positionMs)
            try await sendData(packet, on: connection)
            let ack = try await receiveData(on: connection)
            connection.cancel()
            guard ack.count == 4 && ack.readInt32BE() == 0x4F4B4159 else {
                throw NSError(domain: "DroidLink", code: 7, userInfo: [NSLocalizedDescriptionKey: "Vivo не подтвердил команду музыки"])
            }
        } catch {
            connection.cancel()
            await MainActor.run { musicStatus = "Синхронизация: \(error.localizedDescription)" }
        }
    }

    private func sendChat() {
        guard let device = selectedDevice else { return }
        let message = chatDraft.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !message.isEmpty else { return }
        chatDraft = ""
        Task {
            do {
                let connection = NWConnection(to: device.endpoint, using: .tcp)
                try await startConnection(connection)
                var packet = Data()
                packet.appendBE(Int32(bitPattern: 0x444C4E4B))
                packet.appendBE(Int32(2))
                let bytes = Data(message.utf8)
                packet.appendBE(Int32(bytes.count))
                packet.append(bytes)
                try await sendData(packet, on: connection)
                let ack = try await receiveData(on: connection)
                connection.cancel()
                guard ack.readInt32BE() == 0x4F4B4159 else { throw NSError(domain: "DroidLink", code: 4) }
                await MainActor.run { chatMessages.append("iPhone: " + message) }
            } catch {
                await MainActor.run { status = "Чат: \(error.localizedDescription)" }
            }
        }
    }

    private func applyAndroidMusicCommand(_ action: Int, filename: String, positionMs: Int64) {
        guard let player = musicPlayer else {
            musicStatus = "Сначала выбери трек на iPhone для совместного воспроизведения"
            return
        }
        if action == 1 {
            player.currentTime = Double(positionMs) / 1000.0
            player.play()
            musicPlaying = true
            musicStatus = "Воспроизведение запущено с Vivo"
        } else if action == 2 {
            player.pause()
            musicPlaying = false
            musicStatus = "Пауза включена с Vivo"
        } else if action == 3 {
            player.currentTime = Double(positionMs) / 1000.0
        }
    }

    private func pollMusicControl() async {
        guard let device = selectedDevice else { return }
        let connection = NWConnection(to: device.endpoint, using: .tcp)
        do {
            try await startConnection(connection)
            var packet = Data()
            packet.appendBE(Int32(bitPattern: 0x444C4E4B))
            packet.appendBE(Int32(5))
            try await sendData(packet, on: connection)
            let countData = try await receiveExact(4, on: connection)
            let count = Int(countData.readInt32BE() ?? 0)
            if count > 0 && count <= 20 {
                for _ in 0..<count {
                    let actionData = try await receiveExact(4, on: connection)
                    let action = Int(actionData.readInt32BE() ?? 0)
                    let lengthData = try await receiveExact(4, on: connection)
                    let length = Int(lengthData.readInt32BE() ?? 0)
                    guard length > 0 && length <= 1024 else { break }
                    let nameData = try await receiveExact(length, on: connection)
                    let filename = String(data: nameData, encoding: .utf8) ?? ""
                    let positionData = try await receiveExact(8, on: connection)
                    let position = positionData.readInt64BE() ?? 0
                    await MainActor.run {
                        applyAndroidMusicCommand(action, filename: filename, positionMs: position)
                    }
                }
            }
            connection.cancel()
        } catch {
            connection.cancel()
        }
    }

    private func saveImageToPhotos(_ data: Data) async throws {
        var authorization = PHPhotoLibrary.authorizationStatus(for: .addOnly)
        if authorization == .notDetermined {
            authorization = await withCheckedContinuation { continuation in
                PHPhotoLibrary.requestAuthorization(for: .addOnly) { result in
                    continuation.resume(returning: result)
                }
            }
        }
        guard authorization == .authorized else {
            throw NSError(domain: "DroidLink", code: 21,
                          userInfo: [NSLocalizedDescriptionKey: "Нет разрешения на добавление фото в приложение «Фото». Разреши доступ в настройках iPhone."])
        }
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
            PHPhotoLibrary.shared().performChanges({
                let request = PHAssetCreationRequest.forAsset()
                request.addResource(with: .photo, data: data, options: nil)
            }) { success, error in
                if success { continuation.resume(returning: ()) }
                else { continuation.resume(throwing: error ?? NSError(domain: "DroidLink", code: 22)) }
            }
        }
    }

    private func pollQueuedPhotos() async {
        guard let device = selectedDevice else { return }
        let connection = NWConnection(to: device.endpoint, using: .tcp)
        do {
            try await startConnection(connection)
            var request = Data()
            request.appendBE(Int32(bitPattern: 0x444C4E4B))
            request.appendBE(Int32(6))
            try await sendData(request, on: connection)
            let countData = try await receiveExact(4, on: connection)
            let count = Int(countData.readInt32BE() ?? 0)
            guard count > 0 && count <= 10 else { connection.cancel(); return }
            var savedNames: [String] = []
            for _ in 0..<count {
                let nameLengthData = try await receiveExact(4, on: connection)
                let nameLength = Int(nameLengthData.readInt32BE() ?? 0)
                guard nameLength > 0 && nameLength <= 1024 else { break }
                let nameData = try await receiveExact(nameLength, on: connection)
                let rawName = String(data: nameData, encoding: .utf8) ?? "Vivo-photo.jpg"
                let sizeData = try await receiveExact(8, on: connection)
                let size = Int64(sizeData.readInt64BE() ?? 0)
                guard size > 0 && size <= 20 * 1024 * 1024 else { break }
                let photoData = try await receiveExact(Int(size), on: connection)
                let safeName = URL(fileURLWithPath: rawName).lastPathComponent
                    .replacingOccurrences(of: "/", with: "_")
                let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
                let destination = docs.appendingPathComponent("Vivo-\(safeName)")
                try photoData.write(to: destination, options: .atomic)
                try await saveImageToPhotos(photoData)
                savedNames.append(destination.lastPathComponent)
            }
            connection.cancel()
            if !savedNames.isEmpty {
                await MainActor.run { receivedPhotoStatus = "Получено с Vivo: " + savedNames.joined(separator: ", ") }
            }
        } catch {
            connection.cancel()
            await MainActor.run { receivedPhotoStatus = "Фото не сохранено в «Фото»: \(error.localizedDescription)" }
        }
    }

    private func runFrameBenchmark() async {
        guard let device = selectedDevice else { return }
        await MainActor.run { fpsTesting = true; fpsTestResult = "Подготовка теста…" }
        let started = Date()
        var completed = 0
        var totalRTT: Double = 0
        for frame in 0..<40 {
            if Task.isCancelled { break }
            let connection = NWConnection(to: device.endpoint, using: .tcp)
            do {
                try await startConnection(connection)
                var packet = Data()
                packet.appendBE(Int32(bitPattern: 0x444C4E4B))
                packet.appendBE(Int32(7))
                packet.appendBE(Int32(frame))
                let tick = Date()
                try await sendData(packet, on: connection)
                let response = try await receiveExact(4, on: connection)
                connection.cancel()
                if response.readInt32BE() == Int32(frame) {
                    completed += 1
                    totalRTT += Date().timeIntervalSince(tick) * 1000
                }
            } catch { connection.cancel() }
            await MainActor.run {
                fpsTestResult = "Проверено контрольных кадров: \(completed)/40"
            }
        }
        let elapsed = max(Date().timeIntervalSince(started), 0.001)
        let rate = Double(completed) / elapsed
        let avg = completed > 0 ? totalRTT / Double(completed) : 0
        await MainActor.run {
            fpsTesting = false
            fpsTestResult = String(format: "Кадры канала: %.1f FPS • средний RTT: %.0f мс • успешно: %d/40", rate, avg, completed)
        }
    }

    private func pollLoop() async {
        while !Task.isCancelled {
            if let device = selectedDevice {
                do {
                    let connection = NWConnection(to: device.endpoint, using: .tcp)
                    try await startConnection(connection)
                    var packet = Data()
                    packet.appendBE(Int32(bitPattern: 0x444C4E4B))
                    packet.appendBE(Int32(3))
                    try await sendData(packet, on: connection)
                    let countData = try await receiveExact(4, on: connection)
                    let count = Int(countData.readInt32BE() ?? 0)
                    if count > 0 && count <= 50 {
                        var incoming: [String] = []
                        for _ in 0..<count {
                            let lengthData = try await receiveExact(4, on: connection)
                            let length = Int(lengthData.readInt32BE() ?? 0)
                            guard length > 0 && length <= 8000 else { break }
                            let data = try await receiveExact(length, on: connection)
                            incoming.append("Vivo: " + (String(data: data, encoding: .utf8) ?? ""))
                        }
                        await MainActor.run { chatMessages.append(contentsOf: incoming) }
                    }
                    connection.cancel()
                } catch {
                    // Retry after a temporary Wi-Fi interruption.
                }
            }
            await pollMusicControl()
            await pollQueuedPhotos()
            try? await Task.sleep(nanoseconds: 1_000_000_000)
        }
    }

    private func receiveExact(_ length: Int, on connection: NWConnection) async throws -> Data {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Data, Error>) in
            connection.receive(minimumIncompleteLength: length, maximumLength: length) { data, _, _, error in
                if let error { continuation.resume(throwing: error) }
                else if let data, data.count == length { continuation.resume(returning: data) }
                else { continuation.resume(throwing: NSError(domain: "DroidLink", code: 5)) }
            }
        }
    }

    private func startConnection(_ connection: NWConnection) async throws {
        try await withCheckedThrowingContinuation { continuation in
            let gate = ConnectionContinuation(continuation)
            connection.stateUpdateHandler = { state in
                switch state {
                case .ready: gate.succeed()
                case .failed(let error): gate.fail(error)
                case .cancelled: gate.fail(NSError(domain: "DroidLink", code: -1))
                default: break
                }
            }
            connection.start(queue: .global(qos: .userInitiated))
        }
    }

    private func sendData(_ data: Data, on connection: NWConnection) async throws {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
            connection.send(content: data, completion: .contentProcessed { error in
                if let error { continuation.resume(throwing: error) }
                else { continuation.resume(returning: ()) }
            })
        }
    }

    private func receiveData(on connection: NWConnection) async throws -> Data {
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Data, Error>) in
            connection.receive(minimumIncompleteLength: 4, maximumLength: 4) { data, _, _, error in
                if let error { continuation.resume(throwing: error) }
                else if let data { continuation.resume(returning: data) }
                else { continuation.resume(throwing: NSError(domain: "DroidLink", code: 3)) }
            }
        }
    }
}

final class ConnectionContinuation {
    private let lock = NSLock()
    private var continuation: CheckedContinuation<Void, Error>?
    private var completed = false
    init(_ continuation: CheckedContinuation<Void, Error>) { self.continuation = continuation }
    func succeed() { finish(nil) }
    func fail(_ error: Error) { finish(error) }
    private func finish(_ error: Error?) {
        lock.lock()
        guard !completed else { lock.unlock(); return }
        completed = true
        let c = continuation
        continuation = nil
        lock.unlock()
        if let error { c?.resume(throwing: error) } else { c?.resume(returning: ()) }
    }
}

extension Data {
    mutating func appendBE<T: FixedWidthInteger>(_ value: T) {
        var big = value.bigEndian
        Swift.withUnsafeBytes(of: &big) { append(contentsOf: $0) }
    }
    func readInt32BE() -> Int32? {
        guard count >= 4 else { return nil }
        return (Int32(self[0]) << 24) | (Int32(self[1]) << 16) | (Int32(self[2]) << 8) | Int32(self[3])
    }
    func readInt64BE() -> Int64? {
        guard count >= 8 else { return nil }
        var value: UInt64 = 0
        for byte in self.prefix(8) { value = (value << 8) | UInt64(byte) }
        return Int64(bitPattern: value)
    }
}

struct PhotoPicker: UIViewControllerRepresentable {
    let onPicked: ([(String, Data)]) -> Void
    func makeUIViewController(context: Context) -> PHPickerViewController {
        var config = PHPickerConfiguration(photoLibrary: .shared())
        config.filter = .images
        config.selectionLimit = 20
        let picker = PHPickerViewController(configuration: config)
        picker.delegate = context.coordinator
        return picker
    }
    func updateUIViewController(_ controller: PHPickerViewController, context: Context) {}
    func makeCoordinator() -> Coordinator { Coordinator(onPicked: onPicked) }

    final class Coordinator: NSObject, PHPickerViewControllerDelegate {
        let onPicked: ([(String, Data)]) -> Void
        init(onPicked: @escaping ([(String, Data)]) -> Void) { self.onPicked = onPicked }
        private func loadImageData(from provider: NSItemProvider) async -> Data? {
            await withCheckedContinuation { continuation in
                provider.loadDataRepresentation(forTypeIdentifier: UTType.image.identifier) { data, _ in
                    continuation.resume(returning: data)
                }
            }
        }
        func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
            picker.dismiss(animated: true)
            Task {
                var items: [(String, Data)] = []
                for (index, result) in results.enumerated() {
                    if let data = await loadImageData(from: result.itemProvider) {
                        let name = result.itemProvider.suggestedName ?? "DroidLink-Photo-\(index + 1).jpg"
                        items.append((name, data))
                    }
                }
                await MainActor.run { onPicked(items) }
            }
        }
    }
}

private struct GlassDock: View {
    let onSelect: (Int) -> Void
    @State private var selected = 0
    private let items: [(String, String)] = [
        ("house.fill", "Главная"),
        ("bubble.left.and.bubble.right.fill", "Чат"),
        ("photo.stack.fill", "Фото"),
        ("music.note", "Музыка")
    ]
    var body: some View {
        HStack(spacing: 0) {
            ForEach(items.indices, id: \.self) { index in
                Button { selected = index; onSelect(index) } label: {
                    VStack(spacing: 5) {
                        Image(systemName: items[index].0).font(.system(size: 18, weight: .semibold))
                        Text(items[index].1).font(.system(size: 10, weight: .medium))
                    }
                    .foregroundColor(selected == index ? .white : .white.opacity(0.62))
                    .frame(maxWidth: .infinity).padding(.vertical, 11)
                    .background {
                        if selected == index {
                            RoundedRectangle(cornerRadius: 16).fill(Color.cyan.opacity(0.22))
                                .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.white.opacity(0.18), lineWidth: 1))
                        }
                    }
                }.buttonStyle(.plain)
            }
        }
        .padding(7)
        .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 24))
        .overlay(RoundedRectangle(cornerRadius: 28).stroke(LinearGradient(colors: [Color.white.opacity(0.62), Color.cyan.opacity(0.24), Color.white.opacity(0.10)], startPoint: .topLeading, endPoint: .bottomTrailing), lineWidth: 1))
        .shadow(color: .black.opacity(0.28), radius: 18, y: 8)
        .padding(.horizontal, 22).padding(.top, 8)
        .background(LinearGradient(colors: [Color.clear, Color(red: 0.03, green: 0.07, blue: 0.13).opacity(0.92)], startPoint: .top, endPoint: .bottom))
    }
}
