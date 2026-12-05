# Changelog

## [1.0.5] - 2026-12-05

### Fixed
- Swimming now ends immediately when sprinting stops, regardless of forward input.
- Water exit detection uses a fresh feet-level block check in addition to eye/body checks, so the state is fully cleared as soon as the player leaves water.
- End-of-tick processing rechecks sprinting and water before applying any swim movement.
- Cached movement inputs are cleared on exit.

## [1.0.4] - 2026-12-05

### Fixed
- Swimming now exits as soon as either the body or the eye leaves water, and rechecks at the end of the tick before applying movement, preventing an upward launch after leaving water.
- NoGravity is restored to its previous value on exit instead of being forced off.
- Safe-position search now targets the full standing hitbox and no longer teleports the player upward unconditionally.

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