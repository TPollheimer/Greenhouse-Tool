package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.util.Fmt;

class FlowDetailTest {
	@BeforeAll
	static void data() {
		GameData.loadBundled();
	}

	@Test
	void stepsExitsNotesAndScriptComments() {
		FlowDetail d = FlowDetail.parse(TestFiles.json("flow-detail-sample.json"));
		assertEquals("Tester", d.author);
		assertEquals(1, d.plots.size());
		FlowDetail.PlotFlow plot = d.plots.getFirst();
		assertTrue(plot.loop);
		assertTrue(plot.scripted);
		assertEquals(2, plot.steps.size());

		FlowDetail.Step grow = plot.steps.get(0);
		assertEquals("Grow", grow.title(0));
		assertEquals("Water every login", grow.note);
		assertNotNull(grow.layout);
		assertEquals("https://greenhouse.skyshards.com/designer?layout=M9IxrMmtSXR0hKMkJAQByLIQ4SQ4hS7r6IhqAkIWAA", grow.designerLink());
		assertEquals(List.of("When 4 x Scourroot harvested → Step 2"), grow.exits);

		FlowDetail.Step second = plot.steps.get(1);
		assertEquals("Step 2", second.title(1));
		assertEquals(List.of("When 3 cycles in step or you have 64+ Wheat → Grow (loops back)"), second.exits);

		assertEquals(List.of("Break the Chloronite next to a Glasscorn.", "", "Then water."), plot.scriptNotes);
	}

	@Test
	void markdownBecomesPlainText() {
		FlowDetail d = FlowDetail.parse(TestFiles.json("flow-detail-sample.json"));
		assertEquals("Bold and a link.\n\u2022 first\n\u2022 second", Fmt.plainMarkdown(d.description));
	}
}
