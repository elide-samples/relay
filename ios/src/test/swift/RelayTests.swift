import CoreGraphics
import RelayKit
import Testing

@testable import app

@Test func smallPhotosKeepTheirSize() {
  #expect(fittedSize(CGSize(width: 800, height: 600), maxEdge: 1600) == CGSize(width: 800, height: 600))
}

@Test func largePhotosScaleDownToMaxEdge() {
  #expect(fittedSize(CGSize(width: 4000, height: 3000), maxEdge: 1600) == CGSize(width: 1600, height: 1200))
  #expect(fittedSize(CGSize(width: 3000, height: 4000), maxEdge: 1600) == CGSize(width: 1200, height: 1600))
}

/// parseEvent is marked @Throws so that a bad line reaches Swift as an error. Without it the app would crash.
@Test func parseEventThrowsOnBadInput() {
  #expect(throws: (any Error).self) {
    try ModelKt.parseEvent(text: "<html>502 Bad Gateway</html>")
  }
}
