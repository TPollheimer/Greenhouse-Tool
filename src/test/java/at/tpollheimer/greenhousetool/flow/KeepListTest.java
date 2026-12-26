package at.tpollheimer.greenhousetool.flow;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import at.tpollheimer.greenhousetool.api.FlowDetail;
import at.tpollheimer.greenhousetool.data.GameData;
import at.tpollheimer.greenhousetool.data.Layout;

class KeepListTest {
	/** A real Chloronite layout: its ingredients are mutations too. */
	private static Layout layout;

	@BeforeAll
	static void load() throws Exception {
		GameData.loadBundled();
		var f = Class.forName("at.tpollheimer.greenhousetool.FlowFollowTest").getDeclaredField("CHLORONITE");
		f.setAccessible(true);
		layout = Layout.decode((String) f.get(null));
	}

	private static FlowDetail.Step step(String id, Layout l, String to) {
		FlowDetail.Step s = new FlowDetail.Step();
		s.id = id;
		s.layout = l;
		if (to != null) {
			JsonObject e = new JsonObject();
			e.addProperty("to", to);
			s.exitSpecs.add(e);
		}
		return s;
	}

	private static List<PlotMatch.Plant> planted(int turn, int leaveOut) {
		List<PlotMatch.Plant> out = new ArrayList<>();
		for (Layout.Placement p : PlotMatch.transform(layout.placements(), turn)) if (!p.target()) out.add(new PlotMatch.Plant(p.itemId(), p.row(), p.col(), p.size(), 1, 1, true, true));
		return new ArrayList<>(out.subList(leaveOut, out.size()));
	}

	private static int sum(Map<String, Integer> m) {
		return m.values().stream().mapToInt(Integer::intValue).sum();
	}

	@Test
	void whatTheStepAndTheNextOneStillNeed() {
		FlowDetail.PlotFlow plot = new FlowDetail.PlotFlow();
		plot.steps.add(step("grow", null, "chloronite"));
		plot.steps.add(step("other", null, null));
		plot.steps.add(step("chloronite", layout, null));
		List<PlotMatch.Plant> all = planted(1, 0);
		int inputs = (int) all.stream().filter(p -> GameData.isMutation(p.id())).count();
		assertTrue(inputs > 5, "the layout has mutations to place");
		// The first step has no layout; its exit jumps to the Chloronite one, for which everything is missing
		assertEquals(2, FlowConditions.next(plot, 0));
		assertEquals(inputs, sum(KeepList.toPlace(plot, 0, List.of())));
		// On that step, turned by 90°, with 5 not planted yet
		int left = (int) all.subList(0, 5).stream().filter(p -> GameData.isMutation(p.id())).count();
		assertEquals(left, sum(KeepList.toPlace(plot, 2, planted(1, 5))));
		assertEquals(0, sum(KeepList.toPlace(plot, 2, all)));
		// The last step of a flow that doesn't loop leads nowhere
		assertEquals(-1, FlowConditions.next(plot, 2));
		plot.loop = true;
		assertEquals(0, FlowConditions.next(plot, 2));
	}

	@Test
	void takesOffWhatYouHave() {
		var items = KeepList.of(Map.of("Chloronite", 3, "Duskbloom", 2), Map.of("Chloronite", 1, "Coalroot", 9), Map.of("Chloronite", 1, "Duskbloom", 5), Map.of("Chloronite", 12));
		assertEquals("9× Coalroot, 3× Chloronite", KeepList.text(items));
		assertEquals("3× Chloronite", KeepList.text(KeepList.harvestable(items)));
		assertEquals("Chloronite: keep 4 (3 for your flow, 1 to replace one that decays soon), you have 1", items.get(1).why());
		assertEquals("Coalroot: keep 9 (9 to replace ones that decay soon), you have 0", items.get(0).why());
		assertTrue(KeepList.of(Map.of(), Map.of(), Map.of("Coalroot", 4), Map.of()).isEmpty());
	}
}
