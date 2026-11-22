import UIKit

func fittedSize(_ size: CGSize, maxEdge: CGFloat) -> CGSize {
  let longest = max(size.width, size.height)
  guard longest > maxEdge else { return size }

  let scale = maxEdge / longest
  return CGSize(width: max(1, (size.width * scale).rounded()), height: max(1, (size.height * scale).rounded()))
}

func jpeg(from data: Data, maxEdge: CGFloat = 1600) -> Data? {
  guard let image = UIImage(data: data) else { return nil }
  let pixels = CGSize(width: image.size.width * image.scale, height: image.size.height * image.scale)

  let format = UIGraphicsImageRendererFormat()
  format.scale = 1
  format.opaque = true

  let size = fittedSize(pixels, maxEdge: maxEdge)
  let resized = UIGraphicsImageRenderer(size: size, format: format).image { _ in
    image.draw(in: CGRect(origin: .zero, size: size))
  }

  return resized.jpegData(compressionQuality: 0.85)
}
