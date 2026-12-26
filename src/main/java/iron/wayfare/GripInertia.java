package iron.wayfare;

/** Two damped springs for a gripped load. Units are ticks and blocks per tick.
* Both hands read the same sample. No camera movement or simulated input. */
final class GripInertia {
  private final Spring side = new Spring(), height = new Spring();
  private double last = Double.NaN;
  private float fall;
  private boolean grounded;

  float sideways() { return Math.clamp(side.x, -1.28f, 1.28f); }
  float dip() { return Math.clamp(height.x, -1.16f, 1.12f); }

  void update(double now, double sideways, double dy, boolean ground, boolean free) {
    double dt = now - last;
    if (dt == 0) return;
    if (dt < 0 && dt > -1) return; // Duplicate render pass with a rounded partial tick.
    last = now;
    if (!(dt > 0 && dt <= 5) || Math.abs(dy) > 4 || Math.abs(sideways) > 1.5) {
      side.clear();
      height.clear();
      grounded = ground || !free;
      fall = 0;
      return;
    }
    float horizontal = free ? Math.clamp((float)sideways / .21f, -1, 1) : 0;
    side.advance(horizontal, dt);
    float vertical = 0;
    if (free && !ground) {
      // Follow a rising player a beat late, then lift during the fall.
      vertical = Math.clamp((float)dy * 2.65f, -1, 1);
      if (grounded && dy > .12) height.speed += .34f * vertical;
      fall = Math.max(fall, (float)-dy);
    } else {
      // An actual landing gives one impulse. Steps and camera bob do not.
      if (free && !grounded && fall > .09f)
        height.speed += Math.min(1.76f, 4.75f * fall);
      fall = 0;
    }
    height.advance(vertical, dt);
    grounded = ground || !free;
  }

  void sample(net.minecraft.client.player.LocalPlayer player, double now) {
    float yaw = player.getYRot() * net.minecraft.util.Mth.DEG_TO_RAD;
    double local = (player.getX() - player.xo) * net.minecraft.util.Mth.cos(yaw)
      + (player.getZ() - player.zo) * net.minecraft.util.Mth.sin(yaw);
    update(now, local, player.getY() - player.yo, player.onGround(),
      !player.isPassenger() && !player.isInWaterOrBubble() && !player.getAbilities().flying
      && !punchy.config.PunchyConfig.disableArmPhysics()
      && punchy.client.state.MovementStateMachine.APPLY_TO_ARMS);
  }

  private static final class Spring {
    private float x, speed;
    void clear() { x = speed = 0; }

    // Closed-form underdamped response stays stable across frame rates.
    void advance(float target, double dt) {
      if (x == target && speed == 0) return;
      double decay = Math.exp(-.435 * dt);
      double c = decay * Math.cos(.65 * dt), s = decay * Math.sin(.65 * dt) / .65;
      double d = x - target;
      x = (float)(target + d * c + (speed + .435 * d) * s);
      speed = (float)(speed * c - (.611725 * d + .435 * speed) * s);
      if (Math.abs(speed) + Math.abs(x - target) < .0001f) {
        x = target;
        speed = 0;
      }
    }
  }
}
