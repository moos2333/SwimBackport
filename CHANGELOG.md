# Changelog

## [1.0.10] - 2026-12-27

### Fixed
- Swimming now exits strictly whenever any entry condition stops holding (ladder, spectator, dead, sleeping, noClip), not only on leaving water or stopping sprint.

### Changed
- Unified enter/stay condition into a single predicate and removed the redundant state flag and dead field writes.
- Deduplicated bounding-box resizing and reduced per-tick trig calls from six to four.

## [1.0.9] - 2026-12-16

### Changed
- Non-sprinting players outside swimming now skip the per-tick water block lookup entirely.
- Swim speed attribute uses the canonical attribute instance instead of a string lookup.

## [1.0.8] - 2026-12-15

### Changed
- Removed the per-entity LivingUpdateEvent subscription; swim movement runs in the player tick START handler at the same point before vanilla physics, so zero work is done for non-player entities.
- Swim state is now created only while actually swimming and removed on exit; non-swimming players are skipped early in both tick handlers.
- Swimming movement timing is unchanged, preserving the 1.0.2 surface behavior.

## [1.0.7] - 2026-12-05

### Fixed
- Restored the 1.0.2 movement timing so swimming out of water with jump held no longer produces floating drift.
- Jump suppression and the client input hook were removed; vanilla water physics behaves as in 1.0.2 again.
- Swimming still exits immediately on leaving water or stopping sprint.
- Removed the extra feet-level water check that ended swimming while the head was still underwater and caused jump-driven upward drift.

## [1.0.6] - 2026-12-05

### Fixed
- Holding jump while surfacing no longer causes continued upward drift: the vanilla jump flag is suppressed during swimming and briefly after exiting.
- Swimming state is now always fully reset on exit, including restoring the normal collision box so eye height is computed correctly.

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