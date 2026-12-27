package iron.wayfare;

import static iron.wayfare.TicketScreen.*;

import com.mojang.blaze3d.vertex.PoseStack;
import com.pockyl.diegesis.api.client.*;
import com.pockyl.diegesis.api.scene.CameraRig;
import com.pockyl.diegesis.impl.client.ClientStation;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import org.joml.Quaternionf;
import org.joml.Vector2f;
import org.joml.Vector3f;

/** A companion to book_open in the station's own coordinate system. */
final class StationPad implements StationBehavior, NodePainter {
  private static final StationBehavior NONE = new StationBehavior() {};

  static void register() {
    DiegesisClient.addBehavior(
        view ->
            kitchen(view.type().id()) || kitchen(view.type().scene()) ? new StationPad() : NONE);
  }

  private final PadProjection plane = new PadProjection();
  private final Vector3f right = new Vector3f(), up = new Vector3f(), center = new Vector3f();
  private final Quaternionf orientation = new Quaternionf();
  private CameraRig rig;
  private NodeView node;
  private float span, time, zoom, crease;
  private int height;
  private StationView station;

  @Override
  public void onSceneReady(StationView view) {
    station = view;
    node = view.node("wayfare_order_pad").orElse(null);
    if (node == null) return;
    node.setPainter(this);
    rig = ((ClientStation) view).scene().definition().camera();
    var forward = new Vector3f(rig.target()).sub(rig.position());
    float depth = forward.length() * .64f;
    forward.normalize();
    // Use the recipe book's original plane, independent of its open/closed state or dragging.
    var book = view.node("book_open").orElse(null);
    if (book != null)
      depth = new Vector3f(book.definition().transform().pos()).sub(rig.position()).dot(forward);
    // Stay ahead of even a raised recipe page when the pads overlap.
    depth *= .84f;
    right.set(forward).cross(0, 1, 0);
    if (right.lengthSquared() < 1e-6f) right.set(-1, 0, 0);
    right.normalize();
    up.set(right).cross(forward);
    orientation.identity().lookAlong(forward, up).conjugate();
    center.set(rig.position()).fma(depth, forward);
    span =
        2
            * depth
            * (float)
                Math.tan(Math.toRadians(rig.fov() > 0 ? rig.fov() : mc().options.fov().get()) * .5);
  }

  @Override
  public void onClose(StationView view) {
    if (node != null) node.setVisible(false);
    if (surface == plane) {
      surface = null;
      tips.clear();
    }
  }

  @Override
  public void frame(StationView view, float dt) {
    if (node == null) return;
    var screen = mc().screen;
    if (page == null
        || !view.isFocused()
        || screen == null
        || !DiegesisClient.isStationScreen(screen)
        || DiegesisClient.focusedStation().orElse(null) != view) {
      if (node.isVisible()) onClose(view);
      return;
    }
    layout(screen);
    time += dt;
    float enter = Math.clamp((DiegesisClient.arrival() - .25f) / .75f, 0, 1);
    float appear = enter * enter * (3 - 2 * enter);
    if (appear < .08f) {
      onClose(view);
      return;
    }
    node.setVisible(true);
    height = small() ? 58 : 216;
    crease = crease();
    var win = mc().getWindow();
    float aspect = (float) win.getWidth() / Math.max(1, win.getHeight());
    float sy = span * Math.max(1, rig.keepWidth() / aspect), sx = sy * aspect;
    float unit = Math.min(sy * .42f / 216, sx * .175f / 144);
    float reserve = itemListVisible.getAsBoolean() ? Math.clamp(72f / screen.height, .135f, .36f) : .135f;
    float tx = sx - 144 * unit - sy * .136f, ty = sy - height * unit - sy * reserve;
    travelX = Math.round(screen.width * tx / sx);
    travelY = Math.round(screen.height * ty / sy);
    float mouseX = (float) (mc().mouseHandler.xpos() * screen.width / win.getScreenWidth());
    float mouseY = (float) (mc().mouseHandler.ypos() * screen.height / win.getScreenHeight());
    boolean reading = surface == plane && inside(mouseX, mouseY);
    zoom += ((reading && !dragging ? 1 : 0) - zoom) * Math.min(1, dt * 10);
    float side = (float) (ux - .5), level = (float) (.5 - uy);
    float sway = (float) Math.sin(time * 1.3) * .118f;
    var pos = new Vector3f(center).fma(side * tx, right).fma(level * ty - (1 - appear) * 1.8f, up);
    node.moveTo(pos.x, pos.y + sway, pos.z, 0);
    var tilt =
        new Quaternionf(orientation)
            .rotateY(-.27f * side + .025f * (float) Math.cos(time * .7))
            .rotateX(-.135f + .021f * (float) Math.sin(time * .9) - .25f * (1 - appear))
            .rotateZ(-.05f * side);
    var angles = tilt.getEulerAnglesYXZ(new Vector3f()).mul((float) (180 / Math.PI));
    node.rotateTo(angles.x, angles.y, angles.z, 0);
    node.scaleTo(unit * appear * (1 + .075f * zoom), 0);
  }

  private Vector2f project(float u, float v) {
    Vector3f p = node.toScene(u - 72, height * .5f - v, 0);
    return DiegesisClient.toScreen(station.toWorld(p.x, p.y, p.z)).orElse(null);
  }

  @Override
  public boolean smooth() {
    return true;
  }

  @Override
  public void paint(PoseStack pose, MultiBufferSource buffers, int light) {
    if (page == null
        || last == null
        || last != mc().screen
        || !station.isFocused()
        || height == 0
        || pad != null) return;
    var a = project(0, 0);
    var b = project(144, 0);
    var c = project(144, height);
    var d = project(0, height);
    if (!plane.update(a, b, c, d, height)) {
      if (surface == plane) surface = null;
      return;
    }
    surface = plane;
    x = (int) Math.min(a.x, d.x);
    w = (int) Math.max(b.x, c.x) - x;
    y = (int) Math.min(a.y, b.y);
    h = (int) Math.max(c.y, d.y) - y;
    var win = mc().getWindow();
    var p =
        point(
            mc().mouseHandler.xpos() * last.width / win.getScreenWidth(),
            mc().mouseHandler.ypos() * last.height / win.getScreenHeight());
    boolean over = p.x >= 0 && p.x < 144 && p.y >= 0 && p.y < height && !dragging && former == null;
    tips.clear();
    int lit =
        LightTexture.pack(
            Math.max(12, LightTexture.block(light)), Math.max(12, LightTexture.sky(light)));
    pose.pushPose();
    try {
      pose.scale(1, -1, 1);
      pose.translate(-72, -height * .5f, 0);
      new PaperMesh(pose, buffers, lit)
          .draw(height, crease, over ? (int) p.x : -1, over ? (int) p.y : -1);
    } finally {
      pose.popPose();
    }
  }
}
