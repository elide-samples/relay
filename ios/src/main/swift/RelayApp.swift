import PhotosUI
import RelayKit
import SwiftUI
import UIKit

@main
struct RelayApp: App {
  @StateObject private var shell = Shell()
  @Environment(\.scenePhase) private var phase

  var body: some Scene {
    WindowGroup {
      // Compose handles safe area and keyboard insets.
      ComposeView(controller: shell.controller, onViewer: { shell.viewing = $0 })
        .ignoresSafeArea()
        .statusBarHidden(shell.viewing)
        .photosPicker(isPresented: $shell.picking, selection: $shell.picked, matching: .images)
        .onChange(of: shell.picked) { _, item in shell.selected(item) }
        .onChange(of: shell.picking) { _, open in if !open { shell.pickerClosed() } }
    }
    .onChange(of: phase) { _, phase in shell.entered(phase) }
  }
}

@MainActor
final class Shell: ObservableObject {
  @Published var picking = false
  @Published var picked: PhotosPickerItem?
  @Published var viewing = false

  let services: Services
  let controller: RelayController
  private var pending: ImageDone?
  private var backgroundTask = UIBackgroundTaskIdentifier.invalid

  init() {
    let named = Bundle.main.object(forInfoDictionaryKey: "RelayServer") as? String
    services = Services()
    controller = RelayController(serverUrl: named ?? "http://127.0.0.1:8787", services: services)

    services.controller = controller
    services.shell = self
  }

  func pick(_ done: ImageDone) {
    pending?.complete(jpeg: nil)
    pending = done

    picked = nil
    picking = true
  }

  func selected(_ item: PhotosPickerItem?) {
    guard let item, let done = pending else { return }
    pending = nil
    picked = nil

    Task {
      let data = try? await item.loadTransferable(type: Data.self)
      let photo = await Task.detached { data.flatMap { jpeg(from: $0) } }.value
      done.complete(jpeg: photo)
    }
  }

  // The picker can report dismissal before the selection arrives, so wait a moment before treating it as a cancel.
  func pickerClosed() {
    Task {
      try? await Task.sleep(for: .milliseconds(500))

      if picked == nil, let done = pending {
        pending = nil
        done.complete(jpeg: nil)
      }
    }
  }

  // The background task keeps the stream alive a little longer. Once iOS suspends the app it stops.
  func entered(_ phase: ScenePhase) {
    switch phase {
    case .active:
      controller.foreground(active: true)
      endBackgroundTask()
    case .background:
      controller.foreground(active: false)

      if backgroundTask == .invalid {
        backgroundTask = UIApplication.shared.beginBackgroundTask { [weak self] in
          MainActor.assumeIsolated { self?.endBackgroundTask() }
        }
      }
    default:
      break
    }
  }

  private func endBackgroundTask() {
    guard backgroundTask != .invalid else { return }

    UIApplication.shared.endBackgroundTask(backgroundTask)
    backgroundTask = .invalid
  }
}
