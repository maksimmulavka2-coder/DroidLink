import SwiftUI
import PhotosUI
import UniformTypeIdentifiers

@main
struct DroidLinkApp: App {
    var body: some Scene {
        WindowGroup { ContentView() }
    }
}

struct ContentView: View {
    @State private var host = "192.168.1.138"
    @State private var pickerPresented = false
    @State private var status = "Введи IP-адрес Vivo и выбери фотографии."
    @State private var busy = false

    var body: some View {
        NavigationView {
            ZStack {
                Color(red: 0.03, green: 0.07, blue: 0.13).ignoresSafeArea()
                VStack(spacing: 18) {
                    Image(systemName: "iphone.and.arrow.forward").font(.system(size: 48)).foregroundColor(.cyan)
                    Text("DroidLink").font(.largeTitle.bold()).foregroundColor(.white)
                    Text("Связь iPhone ↔ Android по Wi-Fi").foregroundColor(.gray)
                    VStack(alignment: .leading, spacing: 8) {
                        Text("АДРЕС ANDROID").font(.caption.bold()).foregroundColor(.cyan)
                        TextField("IP-адрес Vivo, например 192.168.1.10", text: $host)
                            .keyboardType(.numbersAndPunctuation).textInputAutocapitalization(.never)
                            .autocorrectionDisabled().padding().background(Color.white.opacity(0.1)).cornerRadius(12)
                            .foregroundColor(.white)
                    }
                    Button { pickerPresented = true } label: {
                        Label("Выбрать фото", systemImage: "photo.on.rectangle.angled")
                            .frame(maxWidth: .infinity).padding()
                            .background(Color.cyan).foregroundColor(.black).cornerRadius(14)
                    }
                    .disabled(busy)
                    Text(status).font(.footnote).foregroundColor(.white.opacity(0.8)).multilineTextAlignment(.center)
                    Spacer()
                    Text("Оба устройства должны быть в одной Wi-Fi сети.").font(.caption).foregroundColor(.gray)
                }.padding(24)
            }
            .navigationBarHidden(true)
        }
        .sheet(isPresented: $pickerPresented) {
            PhotoPicker { images in
                Task { await send(images: images) }
            }
        }
    }

    @MainActor
    private func send(images: [(String, Data)]) async {
        guard !host.trimmingCharacters(in: .whitespaces).isEmpty else {
            status = "Укажи IP-адрес Android."
            return
        }
        busy = true
        defer { busy = false }
        var sent = 0
        for (name, data) in images {
            guard let safeName = name.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed),
                  let url = URL(string: "http://\(host):8765/upload?name=\(safeName)") else {
                status = "Неверный адрес Android."
                return
            }
            var request = URLRequest(url: url)
            request.httpMethod = "POST"
            request.setValue("application/octet-stream", forHTTPHeaderField: "Content-Type")
            do {
                let (_, response) = try await URLSession.shared.upload(for: request, from: data)
                guard let http = response as? HTTPURLResponse, http.statusCode == 200 else {
                    status = "Android отклонил файл: \(name)"
                    return
                }
                sent += 1
                status = "Отправлено \(sent) из \(images.count): \(name)"
            } catch {
                status = "Не удалось подключиться. Проверь IP и Wi-Fi. \(error.localizedDescription)"
                return
            }
        }
        status = "Готово! Отправлено фотографий: \(sent). Открой галерею DroidLink на Vivo."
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
