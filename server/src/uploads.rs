//! Uploaded background pictures and videos: how they are recognised and how large they may be.

pub const IMAGE_LIMIT: usize = 10 * 1024 * 1024;
pub const VIDEO_LIMIT: usize = 100 * 1024 * 1024;

#[derive(Clone, Copy, Debug, PartialEq, Eq)]
pub enum Kind {
    Image,
    Video,
}

impl Kind {
    pub fn name(self) -> &'static str {
        match self {
            Kind::Image => "image",
            Kind::Video => "video",
        }
    }
}

/// Recognises a file by its first bytes. Returns its kind and the extension to store it under.
pub fn sniff(bytes: &[u8]) -> Option<(Kind, &'static str)> {
    if bytes.starts_with(b"\x89PNG\r\n\x1a\n") {
        Some((Kind::Image, "png"))
    } else if bytes.starts_with(&[0xFF, 0xD8, 0xFF]) {
        Some((Kind::Image, "jpg"))
    } else if bytes.len() >= 12 && &bytes[0..4] == b"RIFF" && &bytes[8..12] == b"WEBP" {
        Some((Kind::Image, "webp"))
    } else if bytes.len() >= 12 && &bytes[4..8] == b"ftyp" {
        Some((Kind::Video, "mp4"))
    } else if bytes.starts_with(&[0x1A, 0x45, 0xDF, 0xA3]) {
        Some((Kind::Video, "webm"))
    } else {
        None
    }
}

/// The kind of a stored upload from its extension.
pub fn kind_of_extension(extension: &str) -> Option<Kind> {
    match extension {
        "png" | "jpg" | "webp" => Some(Kind::Image),
        "mp4" | "webm" => Some(Kind::Video),
        _ => None,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn recognises_common_pictures_and_videos() {
        assert_eq!(sniff(b"\x89PNG\r\n\x1a\nrest"), Some((Kind::Image, "png")));
        assert_eq!(sniff(&[0xFF, 0xD8, 0xFF, 0xE0, 0, 0]), Some((Kind::Image, "jpg")));
        assert_eq!(sniff(b"RIFF\x00\x00\x00\x00WEBPVP8 "), Some((Kind::Image, "webp")));
        assert_eq!(sniff(b"\x00\x00\x00\x18ftypmp42"), Some((Kind::Video, "mp4")));
        assert_eq!(sniff(&[0x1A, 0x45, 0xDF, 0xA3, 0, 0, 0, 0, 0, 0, 0, 0]), Some((Kind::Video, "webm")));
    }

    #[test]
    fn refuses_other_files() {
        assert_eq!(sniff(b"hello world, plain text"), None);
        assert_eq!(kind_of_extension("exe"), None);
    }
}
