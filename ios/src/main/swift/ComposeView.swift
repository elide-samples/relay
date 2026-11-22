import RelayKit
import SwiftUI
import UIKit

struct ComposeView: UIViewControllerRepresentable {
  let controller: RelayController
  let onViewer: (Bool) -> Void

  func makeUIViewController(context: Context) -> UIViewController {
    controller.makeViewController(onViewer: { viewing in onViewer(viewing.boolValue) })
  }

  // Nothing to update here, Compose reads the store itself.
  func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
