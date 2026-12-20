package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.greenhousetool.accounts.AccountStore;
import at.tpollheimer.greenhousetool.accounts.PrismImport;
import at.tpollheimer.greenhousetool.accounts.SessionSwitcher;
import at.tpollheimer.greenhousetool.util.Fmt;

/** Lists saved Minecraft accounts; switch, add (Microsoft sign-in), import from Prism Launcher, remove. */
public class AccountsScreen extends Screen {
	private static final int ROW_H = 20;
	private final Screen parent;
	private final List<Ui.Hit> hits = new ArrayList<>();
	private String selectedUuid;
	private String status;
	private int statusColor = Ui.DIM;
	private boolean busy;
	private long removeArmedUntil;
	private double scroll;

	public AccountsScreen(Screen parent) {
		super(Component.literal("Accounts"));
		this.parent = parent;
		SessionSwitcher.rememberLaunchUser();
		if (SessionSwitcher.inWorld()) setStatus("You're in a world: leave it to switch accounts. Adding and importing still work.", Ui.GOLD);
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(parent);
	}

	private void setStatus(String text, int color) {
		status = text;
		statusColor = color;
	}

	private record Row(String uuid, String name, String detail, AccountStore.Account saved, boolean launch) {
	}

	private List<Row> rows() {
		List<Row> rows = new ArrayList<>();
		User launch = SessionSwitcher.launchUser();
		List<AccountStore.Account> saved = AccountStore.accounts();
		saved.sort(Comparator.comparing((AccountStore.Account a) -> a.name == null ? "" : a.name.toLowerCase()));
		boolean launchSaved = false;
		for (AccountStore.Account a : saved) {
			boolean isLaunch = launch != null && launch.getProfileId().toString().equalsIgnoreCase(a.uuid);
			launchSaved |= isLaunch;
			String detail = a.lastUsed > 0 ? "used " + Fmt.duration(System.currentTimeMillis() - a.lastUsed) + " ago" : "saved";
			rows.add(new Row(a.uuid, a.name, detail + (isLaunch ? " · launch account" : ""), a, isLaunch));
		}
		if (launch != null && !launchSaved) rows.addFirst(new Row(launch.getProfileId().toString(), launch.getName(), "launch account (this session only, import from Prism to keep it)", null, true));
		return rows;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		hits.clear();
		int w = Math.min(420, width - 20);
		int x0 = (width - w) / 2, x1 = x0 + w;
		int y0 = 16, y1 = height - 16;
		Ui.panel(g, x0, y0, x1, y1);
		g.text(font, "Accounts", x0 + 8, y0 + 7, 0xFFFFFFFF, true);
		String current = "Playing as " + Minecraft.getInstance().getUser().getName();
		Ui.rightText(g, font, current, x1 - 8, y0 + 7, Ui.GREEN_TEXT);

		int listTop = y0 + 24, listBottom = y1 - 62;
		g.fill(x0 + 4, listTop - 2, x1 - 4, listTop - 1, Ui.PANEL_BORDER);
		List<Row> rows = rows();
		int maxScroll = Math.max(0, rows.size() * ROW_H - (listBottom - listTop));
		scroll = Math.max(0, Math.min(scroll, maxScroll));
		String currentUuid = Minecraft.getInstance().getUser().getProfileId().toString();
		if (rows.isEmpty()) g.text(font, "No accounts yet. Add one or import them from Prism Launcher.", x0 + 10, listTop + 6, Ui.DIM, false);
		g.enableScissor(x0 + 4, listTop, x1 - 4, listBottom);
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int ry = listTop + i * ROW_H - (int) scroll;
			if (ry + ROW_H < listTop || ry > listBottom) continue;
			boolean sel = r.uuid().equalsIgnoreCase(selectedUuid == null ? "" : selectedUuid);
			boolean active = r.uuid().equalsIgnoreCase(currentUuid);
			boolean hover = mx >= x0 + 4 && mx < x1 - 4 && my >= ry && my < ry + ROW_H && my >= listTop && my < listBottom;
			if (sel) {
				g.fill(x0 + 4, ry, x1 - 4, ry + ROW_H - 1, 0x3032A852);
				Ui.border(g, x0 + 4, ry, x1 - 4, ry + ROW_H - 1, Ui.GREEN);
			} else if (hover) g.fill(x0 + 4, ry, x1 - 4, ry + ROW_H - 1, Ui.ROW_HOVER);
			g.text(font, (active ? "▶ " : "") + r.name(), x0 + 10, ry + 2, active ? Ui.GREEN_TEXT : 0xFFFFFFFF, false);
			g.text(font, Ui.clip(font, r.detail(), w - 30), x0 + 10, ry + 11, Ui.FAINT, false);
			if (ry >= listTop && ry + ROW_H <= listBottom) {
				hits.add(new Ui.Hit(x0 + 4, ry, w - 8, ROW_H, () -> {
					if (r.uuid().equalsIgnoreCase(selectedUuid == null ? "" : selectedUuid)) switchTo(r);
					else selectedUuid = r.uuid();
				}, null));
			}
		}
		g.disableScissor();

		// status
		if (status != null) {
			int sy = listBottom + 4;
			for (FormattedCharSequence line : Ui.wrap(font, status, w - 16)) {
				if (sy > y1 - 40) break;
				g.text(font, line, x0 + 8, sy, statusColor, false);
				sy += 10;
			}
		}

		// buttons
		Row sel = null;
		for (Row r : rows) if (r.uuid().equalsIgnoreCase(selectedUuid == null ? "" : selectedUuid)) sel = r;
		Row selFinal = sel;
		boolean canSwitch = !busy && sel != null && !SessionSwitcher.inWorld() && !sel.uuid().equalsIgnoreCase(currentUuid);
		int by = y1 - 38;
		int bx = x0 + 8;
		bx += Ui.button(g, font, hits, bx, by, 70, "Switch", Ui.GREEN, canSwitch, mx, my, () -> switchTo(selFinal), "Play as this account (or double-click it)") + 4;
		bx += Ui.button(g, font, hits, bx, by, 70, "Add account", Ui.TEXT, !busy, mx, my,
				() -> Minecraft.getInstance().gui.setScreen(new MicrosoftLoginScreen(this)), "Sign in with Microsoft (code at microsoft.com/link)") + 4;
		bx += Ui.button(g, font, hits, bx, by, 70, "Import from Prism", Ui.TEXT, !busy, mx, my, this::importPrism, "Copy the accounts you're signed in to in Prism Launcher") + 4;
		boolean armed = System.currentTimeMillis() < removeArmedUntil;
		Ui.button(g, font, hits, bx, by, 50, armed ? "Sure?" : "Remove", Ui.RED, !busy && sel != null && sel.saved() != null, mx, my, () -> {
			if (System.currentTimeMillis() < removeArmedUntil) {
				AccountStore.remove(selFinal.uuid());
				selectedUuid = null;
				removeArmedUntil = 0;
				setStatus("Removed " + selFinal.name() + ".", Ui.DIM);
			} else removeArmedUntil = System.currentTimeMillis() + 4000;
		}, "Forget this account (click twice)");
		Ui.button(g, font, hits, x1 - 8 - 50, by + 18, 50, "Done", Ui.TEXT, true, mx, my, this::onClose, null);

		super.extractRenderState(g, mx, my, delta);
		for (Ui.Hit hit : hits) {
			if (hit.tooltip() != null && hit.contains(mx, my)) {
				g.setComponentTooltipForNextFrame(font, hit.tooltip(), mx, my);
				break;
			}
		}
	}

	private void switchTo(Row r) {
		if (r == null || busy) return;
		if (SessionSwitcher.inWorld()) {
			setStatus("Leave the world or server first, then switch.", Ui.GOLD);
			return;
		}
		busy = true;
		setStatus("Signing in as " + r.name() + "…", Ui.DIM);
		var future = r.saved() != null ? SessionSwitcher.switchTo(r.saved()) : SessionSwitcher.switchToLaunchUser();
		future.whenComplete((name, err) -> Minecraft.getInstance().execute(() -> {
			busy = false;
			if (err != null) setStatus("Couldn't switch: " + message(err), Ui.RED);
			else setStatus("Now playing as " + name + ".", Ui.GREEN_TEXT);
		}));
	}

	private void importPrism() {
		busy = true;
		setStatus("Looking for Prism Launcher's accounts…", Ui.DIM);
		java.util.concurrent.CompletableFuture.supplyAsync(() -> {
			try {
				return PrismImport.find();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}, SessionSwitcher.EXECUTOR).whenComplete((found, err) -> Minecraft.getInstance().execute(() -> {
			busy = false;
			if (err != null) {
				setStatus("Couldn't read Prism's accounts: " + message(err), Ui.RED);
				return;
			}
			if (found == null) {
				setStatus("Didn't find Prism Launcher's accounts.json. Use Add account instead.", Ui.GOLD);
				return;
			}
			if (found.accounts().isEmpty()) {
				setStatus("Prism has no Microsoft accounts saved.", Ui.GOLD);
				return;
			}
			List<String> names = new ArrayList<>();
			for (AccountStore.Account a : found.accounts()) {
				AccountStore.put(a);
				names.add(a.name);
			}
			setStatus("Imported " + String.join(", ", names) + ".", Ui.GREEN_TEXT);
		}));
	}

	static String message(Throwable t) {
		while (t.getCause() != null && (t instanceof RuntimeException || t instanceof java.util.concurrent.CompletionException)) t = t.getCause();
		return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
		if (click.button() == 0) {
			for (Ui.Hit hit : new ArrayList<>(hits)) {
				if (hit.action() != null && hit.contains(click.x(), click.y())) {
					hit.action().run();
					return true;
				}
			}
		}
		return super.mouseClicked(click, doubled);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scroll -= scrollY * ROW_H;
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
