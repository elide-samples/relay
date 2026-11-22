//! Photo validation reads the header without decoding pixel data.
use crate::seam::{Content, Status};
use imagesize::ImageType;

pub const MAX_BYTES: usize = 8 * 1024 * 1024;
pub const MAX_SIDE: usize = 8192;

pub fn inspect(image: &[u8]) -> Result<(i32, u32, u32), (i32, String)> {
  if image.len() > MAX_BYTES {
    return Err((Status::TOO_LARGE.0, "the image is larger than 8 MiB".to_string()));
  }

  let unknown = || {
    (
      Status::INVALID.0,
      "the image is not a JPEG, PNG, GIF or WebP".to_string(),
    )
  };
  let content = match imagesize::image_type(image).map_err(|_| unknown())? {
    ImageType::Jpeg => Content::JPEG,
    ImageType::Png => Content::PNG,
    ImageType::Gif => Content::GIF,
    ImageType::Webp => Content::WEBP,
    _ => return Err(unknown()),
  };

  let size = imagesize::blob_size(image).map_err(|_| unknown())?;
  if size.width == 0 || size.height == 0 {
    return Err(unknown());
  }
  if size.width > MAX_SIDE || size.height > MAX_SIDE {
    return Err((
      Status::INVALID.0,
      "the image is larger than 8192 pixels on a side".to_string(),
    ));
  }

  Ok((content.0, size.width as u32, size.height as u32))
}
