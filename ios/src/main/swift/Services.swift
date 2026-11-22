import AVFoundation
import Foundation
import RelayKit
import UIKit
import UserNotifications

@MainActor
final class Services: NSObject, @preconcurrency IosServices, UNUserNotificationCenterDelegate {
  weak var controller: RelayController?
  weak var shell: Shell?

  private var streams: [Int32: Task<Void, Never>] = [:]
  private var players: [String: AVAudioPlayer] = [:]
  private var askedForNotifications = false
  private let defaults = UserDefaults.standard

  override init() {
    super.init()
    try? AVAudioSession.sharedInstance().setCategory(.ambient)
    UNUserNotificationCenter.current().delegate = self
  }

  func send(method: String, url: String, token: String?, contentType: String?, body: Data?, done: HttpDone) {
    guard let target = URL(string: url) else {
      done.complete(status: 0, body: nil)
      return
    }

    var request = URLRequest(url: target)
    request.httpMethod = method
    request.timeoutInterval = (body?.count ?? 0) > 64 * 1024 ? 30 : 15
    if let token { request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization") }
    if let contentType { request.setValue(contentType, forHTTPHeaderField: "Content-Type") }
    request.httpBody = body

    Task {
      do {
        let (data, response) = try await URLSession.shared.data(for: request)
        done.complete(status: Int32((response as? HTTPURLResponse)?.statusCode ?? 0), body: data)
      } catch {
        done.complete(status: 0, body: nil)
      }
    }
  }

  func openStream(id: Int32, url: String, token: String, sink: StreamSink) {
    guard let target = URL(string: url) else {
      sink.end()
      return
    }

    var request = URLRequest(url: target)
    // The server pings every 20 s, so 45 s without any data means the connection is dead.
    request.timeoutInterval = 45
    request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
    request.setValue("text/event-stream", forHTTPHeaderField: "Accept")

    streams[id] = Task {
      defer {
        streams[id] = nil
        sink.end()
      }

      do {
        let (bytes, response) = try await URLSession.shared.bytes(for: request)
        guard (response as? HTTPURLResponse)?.statusCode == 200 else { return }

        for try await line in bytes.lines {
          sink.line(text: line)
        }
      } catch {
        // Dropped connection. sink.end() in the defer gets the store to reconnect.
      }
    }
  }

  func closeStream(id: Int32) {
    streams.removeValue(forKey: id)?.cancel()
  }

  func pickImage(done: ImageDone) {
    guard let shell else {
      done.complete(jpeg: nil)
      return
    }

    shell.pick(done)
  }

  func loadSound(name: String, wav: Data) {
    let player = try? AVAudioPlayer(data: wav)
    player?.prepareToPlay()
    players[name] = player
  }

  func play(name: String) {
    guard let player = players[name] else { return }

    player.currentTime = 0
    player.play()
  }

  func notify(pin: String, title: String, text: String) {
    let content = UNMutableNotificationContent()
    content.title = title
    content.body = text
    content.sound = .default
    content.threadIdentifier = pin
    content.userInfo = ["pin": pin]

    UNUserNotificationCenter.current().add(UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: nil))
  }

  func clearNotifications(pin: String) {
    let center = UNUserNotificationCenter.current()
    Task {
      let delivered = await center.deliveredNotifications()
      let ids = delivered.compactMap { $0.request.content.threadIdentifier == pin ? $0.request.identifier : nil }
      center.removeDeliveredNotifications(withIdentifiers: ids)
    }
  }

  func listen(active: Bool) {
    guard active, !askedForNotifications else { return }

    askedForNotifications = true
    UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
  }

  func formatTime(epochMs: Int64) -> String {
    let date = Date(timeIntervalSince1970: TimeInterval(epochMs) / 1000)
    let formatter = DateFormatter()
    formatter.timeStyle = .short
    formatter.dateStyle = Calendar.current.isDateInToday(date) ? .none : .short
    return formatter.string(from: date)
  }

  func load() -> String? {
    defaults.string(forKey: "relay.identity")
  }

  func save(text: String?) {
    defaults.set(text, forKey: "relay.identity")
  }

  // Both delegate methods take the completion-handler form. With the async form, Swift calls UIKit's handler on
  // the cooperative pool after the method returns. The handler for a tapped notification asserts that it runs on
  // the main thread, so the app crashed when it was reopened from a notification.
  nonisolated func userNotificationCenter(
    _ center: UNUserNotificationCenter,
    willPresent notification: UNNotification,
    withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
  ) {
    completionHandler([.banner, .sound])
  }

  nonisolated func userNotificationCenter(
    _ center: UNUserNotificationCenter,
    didReceive response: UNNotificationResponse,
    withCompletionHandler completionHandler: @escaping () -> Void
  ) {
    let pin = response.notification.request.content.userInfo["pin"] as? String
    nonisolated(unsafe) let finish = completionHandler
    Task { @MainActor in
      if let pin { controller?.open(pin: pin) }
      finish()
    }
  }
}
