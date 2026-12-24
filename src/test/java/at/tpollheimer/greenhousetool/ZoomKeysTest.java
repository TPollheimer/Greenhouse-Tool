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

	@Test
	void onlyBlocksYouCanWarpTo() {
		assertFalse(ZoomMath.shouldZoom(null, 24, 61, false)); // looking at the sky
		assertFalse(ZoomMath.shouldZoom(61.5, 24, 61, false)); // too far to warp
		assertFalse(ZoomMath.shouldZoom(62.0, 24, 61, true)); // out at once past the range
		assertTrue(ZoomMath.shouldZoom(61.0, 24, 61, false));
		assertTrue(ZoomMath.shouldZoom(30.0, 24, 61, false));
		assertFalse(ZoomMath.shouldZoom(20.0, 24, 61, false)); // too close
		assertTrue(ZoomMath.shouldZoom(23.5, 24, 61, true)); // stays in near the edge
		assertFalse(ZoomMath.shouldZoom(22.5, 24, 61, true));
		assertTrue(ZoomMath.shouldZoom(3.0, 0, 61, false)); // "always": any block in reach
	}
}
