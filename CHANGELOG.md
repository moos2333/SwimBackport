# Changelog

## [1.0.3] - 2026-12-04

### Fixed
- Swimming movement is now applied after the tick's previous-position snapshot, restoring smooth entity interpolation.
- Sneaking hitbox and eye height are no longer overwritten outside swimming.
- Exiting swimming near a low ceiling now checks the actual target height.

### Changed
- Swimming state is now stored in a synchronized map for integrated server thread safety.
- Swimming movement avoids per-tick vector allocations and skips unused speed lookups while idle.
- Player bounding boxes are only rebuilt when the size actually changes.

## [1.0.0] - 2023-09-15

### Added
- This is a default template changelog that follows the [KeepAChangelog Convention](https://keepachangelog.com/en/1.1.0/)