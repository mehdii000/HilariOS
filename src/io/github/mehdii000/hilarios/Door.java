package io.github.mehdii000.hilarios;

import android.service.quicksettings.*;

/**
 * A button in HyperOS's own control centre that leads to ours. Its real work: HyperOS wakes the apps behind its buttons
 * whenever that panel opens, whichever way. For a swipe sideways inside the messages this is the only sign there is:
 * the focus stays where it was, so Android reports nothing, and the message HyperOS itself sends out is only for apps
 * signed by Xiaomi. Needs no permission.
 */
public final class Door extends TileService {
  /** HyperOS's panel is open. */
  static volatile boolean open;

  @Override
  public void onStartListening() {
    open = true;
    Tile t = getQsTile();
    if (t != null && t.getState() != Tile.STATE_INACTIVE) {
      t.setState(Tile.STATE_INACTIVE);
      t.updateTile();
    }
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g::sideways);
  }

  @Override
  public void onStopListening() {
    open = false;
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g::gone);
  }

  @Override
  public void onClick() {
    Gestures g = Gestures.self;
    if (g != null) g.ui.post(g::ours);
  }
}
