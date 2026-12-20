package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.meme.DropText;
import at.tpollheimer.greenhousetool.zoom.EtherwarpZoom;

class DropAndZoomTest {
	@Test
	void ownDyeDropsCount() {
		assertEquals("Wild Strawberry Dye", DropText.dyeDrop("RARE DROP! Wild Strawberry Dye (+342% ✯ Magic Find)", "Tobi"));
		assertEquals("Mango Dye", DropText.dyeDrop("WOW! You found a Mango Dye!", "Tobi"));
		assertEquals("Nyanza Dye", DropText.dyeDrop("WOW! [MVP+] Tobi found a Nyanza Dye #1,234!", "Tobi"));
		assertEquals("Matcha Dye", DropText.dyeDrop("CRAZY RARE DROP! Matcha Dye", null));
	}

	@Test
	void otherDyeTextDoesNot() {
		assertNull(DropText.dyeDrop("WOW! [MVP+] SomeoneElse found a Nyanza Dye #1,234!", "Tobi"));
		assertNull(DropText.dyeDrop("[MVP+] Tobi: wild strawberry dye when? Wild Strawberry Dye pls", "Tobi"));
		assertNull(DropText.dyeDrop("[Bazaar] Bought 1x Wild Strawberry Dye for 40,000,000 coins!", "Tobi"));
		assertNull(DropText.dyeDrop("You purchased Mango Dye for 12,000,000 coins!", "Tobi"));
		assertNull(DropText.dyeDrop("[Greenhouse Tool] You found a Mango Dye!", "Tobi"));
		assertNull(DropText.dyeDrop("RARE DROP! Glossy Gemstone", "Tobi"));
	}

	@Test
	void dyeItems() {
		assertTrue(DropText.isDye("DYE_WILD_STRAWBERRY", "Wild Strawberry Dye"));
		assertTrue(DropText.isDye("", "Mango Dye"));
		assertFalse(DropText.isDye("INK_SACK", "Ink Sack"));
		assertFalse(DropText.isDye("INK_SACK", "Lime Dye")); // plain vanilla dye: no montage
	}

	@Test
	void zoomEasesInAndOut() {
		float p = 0;
		for (int i = 0; i < 5; i++) p = EtherwarpZoom.step(p, true, 0.02f, 0.2f);
		assertEquals(0.5f, p, 1e-4);
		assertEquals(0.85f, EtherwarpZoom.factor(0.5f, 30), 1e-4); // halfway in time = halfway in zoom
		assertEquals(0.7f, EtherwarpZoom.factor(1, 30), 1e-4);
		assertEquals(1f, EtherwarpZoom.factor(0, 30), 1e-4);
		assertTrue(EtherwarpZoom.factor(0.1f, 30) > 0.98f); // slow start
		assertEquals(1f, EtherwarpZoom.step(0, true, 0.001f, 0), 0); // instant
		assertEquals(0f, EtherwarpZoom.step(1, false, 1f, 0.2f), 0);
	}
}
