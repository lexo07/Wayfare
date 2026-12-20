package iron.wayfare;

import org.joml.Matrix3f;
import org.joml.Vector2f;
import org.joml.Vector3f;

/**
 * Perspective mapping from a physical sheet to GUI coordinates and back. The four corners include
 * the current station camera, sway and grab offset.
 */
final class PadProjection {
  private final Matrix3f paper = new Matrix3f(), screen = new Matrix3f();

  boolean update(Vector2f a, Vector2f b, Vector2f c, Vector2f d, float height) {
    if (a == null || b == null || c == null || d == null) return false;
    // Solve the two perspective coefficients for a,b,c,d clockwise from top left.
    float ex = a.x - b.x + c.x - d.x, ey = a.y - b.y + c.y - d.y;
    float bx = b.x - c.x, by = b.y - c.y, dx = d.x - c.x, dy = d.y - c.y;
    float det = bx * dy - by * dx;
    if (Math.abs(det) < 1) return false;
    float p = (ex * dy - ey * dx) / det, q = (ey * bx - ex * by) / det;
    screen
        .set(
            b.x * (1 + p) - a.x,
            b.y * (1 + p) - a.y,
            p,
            d.x * (1 + q) - a.x,
            d.y * (1 + q) - a.y,
            q,
            a.x,
            a.y,
            1)
        .scale(1f / 144, 1f / height, 1);
    screen.invert(paper);
    return true;
  }

  private static Vector2f map(Matrix3f m, double x, double y) {
    Vector3f p = m.transform(new Vector3f((float) x, (float) y, 1));
    return new Vector2f(p.x / p.z, p.y / p.z);
  }

  Vector2f onPage(double x, double y) {
    return map(paper, x, y);
  }

  Vector2f onScreen(double u, double v) {
    return map(screen, u, v);
  }
}
