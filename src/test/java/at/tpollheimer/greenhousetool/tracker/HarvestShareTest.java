package at.tpollheimer.greenhousetool.tracker;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Two players' harvests in one history, each counted once. */
class HarvestShareTest {
	private static final long H = 3_600_000L, NOW = 1_800_000_000_000L;

	private static TrackerData data(long since, long... starts) {
		TrackerData d = new TrackerData();
		d.trackingSince = since;
		for (long start : starts) {
			var s = new TrackerData.Session();
			s.start = start;
			s.end = start + 60_000;
			s.cells = 10;
			s.items.put("wheat", 100.0);
			d.sessions.add(s);
		}
		return d;
	}

	private static List<Long> starts(TrackerData d) {
		return d.sessions.stream().map(s -> s.start).toList();
	}

	@Test
	void hisHarvestsComeIntoMine(@TempDir Path dir) throws Exception {
		TrackerData me = data(NOW - 90 * H, NOW - 80 * H, NOW - 20 * H), him = data(NOW - 100 * H, NOW - 50 * H, NOW - 5 * H);
		me.stageAnchor = 42;
		him.stageAnchor = 7;
		assertEquals("harvests-Me_1.json", HarvestShare.export(me, dir, "Me_1").getFileName().toString());
		HarvestShare.export(him, dir, "Him");
		var r = HarvestShare.importAll(me, dir, NOW);
		assertEquals(2, r.files());
		assertEquals(2, r.added());
		assertEquals(2, r.known(), "my own export");
		assertEquals(List.of(NOW - 80 * H, NOW - 50 * H, NOW - 20 * H, NOW - 5 * H), starts(me), "in order of time");
		assertEquals(NOW - 100 * H, me.trackingSince);
		assertEquals(42, me.stageAnchor, "my growth timer stays");
		assertEquals(400.0, me.itemsSince(0).get("wheat"));
		// Again: nothing twice
		assertEquals(0, HarvestShare.importAll(me, dir, NOW).added());
		assertEquals(4, me.sessions.size());
	}

	@Test
	void theExportHoldsOnlyHarvests(@TempDir Path dir) throws Exception {
		TrackerData me = data(NOW - H, NOW - H);
		me.stageAnchor = 42;
		String text = Files.readString(HarvestShare.export(me, dir, null));
		assertTrue(text.contains("sessions"));
		assertFalse(text.contains("stageAnchor"));
		assertEquals("harvests-me.json", HarvestShare.fileName("../"));
	}

	@Test
	void aWholeTrackerFileWorksAndRubbishIsSkipped(@TempDir Path dir) throws Exception {
		Files.writeString(dir.resolve("tracker.json"), new com.google.gson.Gson().toJson(data(NOW - 9 * H, NOW - 8 * H)));
		Files.writeString(dir.resolve("broken.json"), "{ not json");
		Files.writeString(dir.resolve("bad.json"), "{\"sessions\":[null,{\"start\":5,\"end\":1,\"items\":{\"wheat\":1}},{\"start\":1,\"end\":2,\"items\":{\"wheat\":-4}}]}");
		TrackerData me = data(0);
		var r = HarvestShare.importAll(me, dir, NOW);
		assertEquals(1, r.unreadable());
		assertEquals(1, r.added());
		assertEquals(List.of(NOW - 8 * H), starts(me));
		assertEquals(0, HarvestShare.importAll(me, dir.resolve("none"), NOW).files());
	}
}
