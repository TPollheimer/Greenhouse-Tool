package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.greenhousetool.accounts.AccountStore;
import at.tpollheimer.greenhousetool.accounts.PrismImport;
import at.tpollheimer.greenhousetool.accounts.SessionSwitcher;
import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.theme.Theme;
import at.tpollheimer.greenhousetool.util.Fmt;

/** Saved Minecraft accounts: switch, add (Microsoft sign-in), import from Prism Launcher, remove. */
public class AccountsScreen extends BaseScreen {
	private static final int ROW_H = 22;
	private final Screen parent;
	private final Hits hits = new Hits();
	private String selectedUuid;
	private String status;
	private int statusKind; // 0 info, 1 good, 2 warn, 3 bad
	private boolean busy;
	private long removeArmedUntil;
	private double scroll;

	public AccountsScreen(Screen parent) {
		super(Component.literal("Accounts"));
		this.parent = parent;
		SessionSwitcher.rememberLaunchUser();
		if (SessionSwitcher.inWorld()) setStatus("You're in a world: leave it to switch accounts. Adding and importing still work.", 2);
	}

	@Override
	public void onClose() {
		Platform.setScreen(parent);
	}

	private void setStatus(String text, int kind) {
		status = text;
		statusKind = kind;
	}

	public record Row(String uuid, String name, String detail, AccountStore.Account saved, boolean launch) {
	}

	public List<Row> rows() {
		List<Row> rows = new ArrayList<>();
		User launch = SessionSwitcher.launchUser();
		List<AccountStore.Account> saved = AccountStore.accounts();
		saved.sort(Comparator.comparing((AccountStore.Account a) -> a.name == null ? "" : a.name.toLowerCase(Locale.ROOT)));
		boolean launchSaved = false;
		for (AccountStore.Account a : saved) {
			boolean isLaunch = launch != null && launch.getProfileId().toString().equalsIgnoreCase(a.uuid);
			launchSaved |= isLaunch;
			String detail = a.lastUsed > 0 ? "used " + Fmt.duration(System.currentTimeMillis() - a.lastUsed) + " ago" : "saved";
			rows.add(new Row(a.uuid, a.name, detail + (isLaunch ? " · launch account" : ""), a, isLaunch));
		}
		if (launch != null && !launchSaved) rows.addFirst(new Row(launch.getProfileId().toString(), launch.getName(), "launch account (this session only; import from Prism to keep it)", null, true));
		return rows;
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		List<Row> rows = rows();
		int w = Math.min(440, width - 24);
		int h = Math.max(190, Math.min(height - 36, 120 + rows.size() * ROW_H + (status != null ? 20 : 0)));
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = (height - h) / 2, y1 = y0 + h;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("ACCOUNTS", x0 + 10, y0 + 8);
		p.rightText("Playing as " + Minecraft.getInstance().getUser().getName(), x1 - 10, y0 + 8, t.good);

		int listTop = y0 + 26, listBottom = y1 - 64;
		g.fill(x0 + 6, listTop - 3, x1 - 6, listTop - 2, Painter.alpha(t.chipBorder, 0x80));
		double max = Math.max(0, rows.size() * ROW_H - (listBottom - listTop));
		scroll = Math.max(0, Math.min(scroll, max));
		String current = Minecraft.getInstance().getUser().getProfileId().toString();
		if (rows.isEmpty()) g.text("No accounts yet. Add one or import them from Prism Launcher.", x0 + 12, listTop + 6, t.textSecondary, false);
		g.scissor(x0 + 6, listTop, x1 - 6, listBottom);
		for (int i = 0; i < rows.size(); i++) {
			Row r = rows.get(i);
			int ry = listTop + i * ROW_H - (int) scroll;
			if (ry + ROW_H < listTop || ry > listBottom) continue;
			boolean sel = r.uuid().equalsIgnoreCase(selectedUuid == null ? "" : selectedUuid);
			boolean active = r.uuid().equalsIgnoreCase(current);
			boolean hover = my >= listTop && my < listBottom && p.hover(x0 + 6, ry, w - 12, ROW_H);
			p.row(x0 + 6, ry, x1 - 6, ROW_H, i, sel, hover);
			g.text((active ? "▶ " : "") + r.name(), x0 + 12, ry + 3, active ? t.good : t.heading, t.textShadow);
			g.text(g.clip(r.detail(), w - 30), x0 + 12, ry + 12, t.textFaint, false);
			int hy = Math.max(ry, listTop), hh = Math.min(ry + ROW_H, listBottom) - hy;
			hits.add(x0 + 6, hy, w - 12, hh, () -> {
				if (r.uuid().equalsIgnoreCase(selectedUuid == null ? "" : selectedUuid)) switchTo(r);
				else selectedUuid = r.uuid();
			}, null);
		}
		g.endScissor();

		if (status != null) {
			int sy = listBottom + 4;
			int color = statusKind == 1 ? t.good : statusKind == 2 ? t.warn : statusKind == 3 ? t.bad : t.textSecondary;
			for (FormattedCharSequence line : g.wrap(status, w - 20)) {
				if (sy > y1 - 42) break;
				g.text(line, x0 + 10, sy, color, false);
				sy += 10;
			}
		}

		Row sel = null;
		for (Row r : rows) if (r.uuid().equalsIgnoreCase(selectedUuid == null ? "" : selectedUuid)) sel = r;
		Row s = sel;
		boolean canSwitch = !busy && sel != null && !SessionSwitcher.inWorld() && !sel.uuid().equalsIgnoreCase(current);
		int by = y1 - 38, bx = x0 + 10;
		bx += p.button(bx, by, 60, "Switch", t.accentPrimary, true, canSwitch, () -> switchTo(s), "Play as this account (or double-click it)") + 4;
		bx += p.button(bx, by, 70, "Add account", t.text, false, !busy, () -> Platform.setScreen(new MicrosoftLoginScreen(this)), "Sign in with Microsoft (code at microsoft.com/link)") + 4;
		bx += p.button(bx, by, 70, "Import from Prism", t.text, false, !busy, this::importPrism, "Copy the accounts you're signed in to in Prism Launcher") + 4;
		boolean armed = System.currentTimeMillis() < removeArmedUntil;
		p.button(bx, by, 50, armed ? "Sure?" : "Remove", t.accentDanger, false, !busy && sel != null && sel.saved() != null, () -> {
			if (System.currentTimeMillis() < removeArmedUntil) {
				AccountStore.remove(s.uuid());
				selectedUuid = null;
				removeArmedUntil = 0;
				setStatus("Removed " + s.name() + ".", 0);
			} else removeArmedUntil = System.currentTimeMillis() + 4000;
		}, "Forget this account (click twice)");
		p.button(x1 - 10 - 50, by + 19, 50, "Done", t.text, false, true, this::onClose, null);
	}

	@Override
	protected void drawOverlay(Gfx g, int mx, int my, float delta) {
		List<Component> tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(tip, mx, my);
	}

	private void switchTo(Row r) {
		if (r == null || busy) return;
		if (SessionSwitcher.inWorld()) {
			setStatus("Leave the world or server first, then switch.", 2);
			return;
		}
		busy = true;
		setStatus("Signing in as " + r.name() + "…", 0);
		var future = r.saved() != null ? SessionSwitcher.switchTo(r.saved()) : SessionSwitcher.switchToLaunchUser();
		future.whenComplete((name, err) -> Minecraft.getInstance().execute(() -> {
			busy = false;
			if (err != null) setStatus("Couldn't switch: " + message(err), 3);
			else setStatus("Now playing as " + name + ".", 1);
		}));
	}

	private void importPrism() {
		busy = true;
		setStatus("Looking for Prism Launcher's accounts…", 0);
		java.util.concurrent.CompletableFuture.supplyAsync(() -> {
			try {
				return PrismImport.find();
			} catch (Exception e) {
				throw new RuntimeException(e);
			}
		}, SessionSwitcher.EXECUTOR).whenComplete((found, err) -> Minecraft.getInstance().execute(() -> {
			busy = false;
			if (err != null) setStatus("Couldn't read Prism's accounts: " + message(err), 3);
			else if (found == null) setStatus("Didn't find Prism Launcher's accounts.json. Use Add account instead.", 2);
			else if (found.accounts().isEmpty()) setStatus("Prism has no Microsoft accounts saved.", 2);
			else {
				List<String> names = new ArrayList<>();
				for (AccountStore.Account a : found.accounts()) {
					AccountStore.put(a);
					names.add(a.name);
				}
				setStatus("Imported " + String.join(", ", names) + ".", 1);
			}
		}));
	}

	static String message(Throwable t) {
		while (t.getCause() != null && (t instanceof RuntimeException || t instanceof java.util.concurrent.CompletionException)) t = t.getCause();
		return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}

	@Override
	protected boolean scroll(double x, double y, double amount) {
		scroll -= amount * ROW_H;
		return true;
	}
}
