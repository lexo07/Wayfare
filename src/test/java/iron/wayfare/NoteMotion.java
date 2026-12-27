package iron.wayfare;

/** Deterministic mouse and keyboard gestures. No game or graphics context needed. */
public final class NoteMotion {
  private static void check(boolean ok, String reason) {
    if (!ok) throw new AssertionError(reason);
  }

  private static void settled(NoteTurn paper, boolean back) {
    check(!paper.active() && paper.phase == 0 && paper.lift == 0, "Paper didn't settle flat");
    check(paper.back == back, "Wrong side of note");
  }

  public static void main(String[] args) {
    for (int direction : new int[]{-1, 1}) {
      double edge = -70 * direction;
      var paper = new NoteTurn();
      paper.press(edge, 30, 0);
      paper.drag(edge + direction * 63, -5);
      float angle = paper.phase;
      check(angle * direction > 0 && Math.abs(angle) < .5, "Drag direction");
      paper.advance(4000);
      check(paper.phase == angle, "A held note moved by itself");
      paper.drag(edge + direction * 105, 40);
      check(Math.abs(paper.phase) > .5, "Didn't pass the midpoint");
      paper.drag(edge + direction * 25, 35);
      check(!paper.release(edge + direction * 25, 35, 4100), "Reversing should cancel the turn");
      paper.advance(4600);
      settled(paper, false);

      paper.press(edge, 0, 5000);
      check(paper.release(edge + direction * 110, -9, 5010), "Turn past halfway");
      paper.advance(5060);
      float caught = paper.phase;
      paper.press(-edge, 10, 5060);
      check(paper.phase == caught, "A second grab snapped back to the start");
      paper.drag(-edge + direction * 200, 8);
      paper.release(-edge + direction * 200, 8, 5500);
      paper.advance(6000);
      settled(paper, true);

      paper.press(edge, 0, 6100);
      check(paper.release(edge + 1, 1, 6120), "Slight pointer movement should count as a click");
      check(!paper.tap(6130), "A second keypress restarted the turn");
      paper.advance(6700);
      settled(paper, false);
      check(paper.tap(6800), "Keyboard turn");
      paper.advance(7300);
      settled(paper, true);
    }
  }
}
