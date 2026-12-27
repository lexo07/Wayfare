package iron.wayfare;

/**
 * Motion of one sheet, in half-turns. Dragging controls the travel of its edge.
 * The pointer may stop or reverse at any time, including during the release.
 */
final class NoteTurn {
  private static final float TAP = 2.5f;
  private double startX, startY;
  private float startTravel, from, target, liftAtRelease;
  private long since, duration;
  private boolean held, moved;
  boolean back;
  float phase, grip, lift;

  boolean active() { return held || duration != 0; }
  boolean holding() { return held; }

  void press(double x, double y, long now) {
    advance(now);
    startX = x;
    startY = y;
    startTravel = Math.copySign(.5f - .5f * (float)Math.cos(Math.PI * phase), phase);
    if (duration == 0) grip = (float)Math.clamp(y / 97, -1, 1);
    duration = 0;
    from = phase;
    liftAtRelease = lift;
    held = true;
    moved = false;
  }

  void drag(double x, double y) {
    if (!held) return;
    double dx = x-startX, dy = y-startY;
    if (!moved && Math.hypot(dx, dy) < TAP) return;
    moved = true;
    // A rotated edge travels along a circle. Solve its angle from the mouse displacement.
    double travel = Math.clamp(startTravel + dx / 158, -1, 1);
    phase = (float)Math.copySign(Math.acos(1 - 2*Math.abs(travel)) / Math.PI, travel);
    lift = (float)Math.clamp(liftAtRelease + dy*.23, -12, 12);
  }

  boolean release(double x, double y, long now) {
    if (!held) return false;
    drag(x,y);
    held = false;
    if (!moved && from == 0) return settle(startX < 0 ? 1 : -1, now);
    return settle(Math.abs(phase) >= .5f ? Math.signum(phase) : 0, now);
  }

  boolean tap(long now) {
    if (active()) return false;
    grip = -.4f;
    return settle(back ? 1 : -1, now);
  }

  private boolean settle(float end, long now) {
    target = end;
    from = phase;
    liftAtRelease = lift;
    since = now;
    duration = (long)(95 + 300 * Math.abs(from - target));
    if (from == target) finish();
    return end != 0;
  }

  void advance(long now) {
    if (duration == 0) return;
    float t = Math.clamp((float)(now - since) / duration, 0, 1);
    if (t >= 1) {
      finish();
      return;
    }
    float blend = t * t * (3 - 2*t);
    phase = from + (target - from)*blend;
    lift = liftAtRelease * (1 - blend);
  }

  private void finish() {
    if (target != 0) back = !back;
    phase = lift = 0;
    duration = 0;
  }
}
