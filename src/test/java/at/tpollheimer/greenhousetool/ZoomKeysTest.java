package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.zoom.EtherwarpZoom;

/** Other mods' zoom keys make the etherwarp zoom stand aside. */
class ZoomKeysTest {
	@Test
	void otherZoomMods() {
		assertTrue(EtherwarpZoom.isOtherZoomKey("zoomify.key.zoom"));
		assertTrue(EtherwarpZoom.isOtherZoomKey("key.ok_zoomer.zoom"));
		assertTrue(EtherwarpZoom.isOtherZoomKey("key.logical_zoom.zoom"));
		assertFalse(EtherwarpZoom.isOtherZoomKey("key.greenhouse_tool.zoom"));
		assertFalse(EtherwarpZoom.isOtherZoomKey("key.sneak"));
	}
}
