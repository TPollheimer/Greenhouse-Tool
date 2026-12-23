package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.zoom.ZoomMath;

/** Other mods' zoom keys make the etherwarp zoom stand aside. */
class ZoomKeysTest {
	@Test
	void otherZoomMods() {
		assertTrue(ZoomMath.isOtherZoomKey("zoomify.key.zoom"));
		assertTrue(ZoomMath.isOtherZoomKey("key.ok_zoomer.zoom"));
		assertTrue(ZoomMath.isOtherZoomKey("key.logical_zoom.zoom"));
		assertFalse(ZoomMath.isOtherZoomKey("key.greenhouse_tool.zoom"));
		assertFalse(ZoomMath.isOtherZoomKey("key.sneak"));
	}
}
