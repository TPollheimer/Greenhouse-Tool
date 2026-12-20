package at.tpollheimer.greenhousetool.ui;

import java.util.List;
import java.util.concurrent.CompletableFuture;

import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import at.tpollheimer.greenhousetool.accounts.AccountStore;
import at.tpollheimer.greenhousetool.accounts.MicrosoftAuth;
import at.tpollheimer.greenhousetool.accounts.SessionSwitcher;
import at.tpollheimer.greenhousetool.compat.BaseScreen;
import at.tpollheimer.greenhousetool.compat.Gfx;
import at.tpollheimer.greenhousetool.compat.Platform;
import at.tpollheimer.greenhousetool.theme.Theme;

/** Microsoft sign-in with a device code: open microsoft.com/link, enter the code, sign in. The game never sees your password. */
public class MicrosoftLoginScreen extends BaseScreen {
	private final AccountsScreen parent;
	private final Hits hits = new Hits();
	private volatile boolean cancelled;
	private volatile MicrosoftAuth.DeviceCode code;
	private volatile String status = "Asking Microsoft for a code…";
	private volatile int statusKind;
	private volatile boolean finished;

	public MicrosoftLoginScreen(AccountsScreen parent) {
		super(Component.literal("Add Microsoft account"));
		this.parent = parent;
		start();
	}

	private void start() {
		String clientId = SessionSwitcher.clientId();
		CompletableFuture.runAsync(() -> {
			try {
				code = MicrosoftAuth.requestDeviceCode(clientId);
				status = "Waiting for you to sign in…";
				MicrosoftAuth.MsaTokens tokens = MicrosoftAuth.pollDeviceCode(clientId, code, () -> cancelled);
				if (tokens == null) return;
				status = "Signed in. Getting your Minecraft profile…";
				MicrosoftAuth.MinecraftLogin login = MicrosoftAuth.minecraftLogin(tokens.accessToken());
				AccountStore.Account account = new AccountStore.Account();
				account.uuid = login.uuid().toString();
				account.name = login.name();
				account.refreshToken = tokens.refreshToken();
				account.clientId = clientId;
				account.accessToken = login.accessToken();
				account.accessExpiresAt = login.expiresAt();
				AccountStore.put(account);
				status = "Added " + login.name() + ".";
				statusKind = 1;
				finished = true;
			} catch (Exception e) {
				status = "Sign-in failed: " + AccountsScreen.message(e);
				statusKind = 3;
				finished = true;
			}
		}, SessionSwitcher.EXECUTOR);
	}

	@Override
	public void onClose() {
		cancelled = true;
		Platform.setScreen(parent);
	}

	@Override
	protected void draw(Gfx g, int mx, int my, float delta) {
		hits.begin();
		Painter p = new Painter(g, hits, mx, my);
		Theme t = p.t;
		p.backdrop(width, height);
		int w = Math.min(360, width - 24), h = 160;
		int x0 = (width - w) / 2, x1 = x0 + w, y0 = (height - h) / 2, y1 = y0 + h;
		if (t.hasFrame) p.frame(x0 - 8, y0 - 8, x1 + 8, y1 + 8);
		p.panel(t.panel, x0, y0, x1, y1);
		p.title("ADD ACCOUNT", x0 + 10, y0 + 8);
		int y = y0 + 28;
		MicrosoftAuth.DeviceCode c = code;
		if (c != null && !finished) {
			g.text("1. Open " + c.verificationUri(), x0 + 12, y, t.text, false);
			y += 12;
			g.text("2. Enter this code and sign in:", x0 + 12, y, t.text, false);
			y += 14;
			g.push();
			g.translate((x0 + x1) / 2f - g.width(c.userCode()), y);
			g.scale(2f);
			g.text(c.userCode(), 0, 0, t.coins, t.textShadow);
			g.pop();
			y += 24;
		}
		int color = statusKind == 1 ? t.good : statusKind == 3 ? t.bad : t.textSecondary;
		for (FormattedCharSequence line : g.wrap(status, w - 24)) {
			g.text(line, x0 + 12, y, color, false);
			y += 10;
		}
		int by = y1 - 22, bx = x0 + 10;
		if (c != null && !finished) {
			bx += p.button(bx, by, 70, "Open link", t.accentPrimary, true, true, () -> Platform.openUri(c.verificationUri()), "Opens the Microsoft page in your browser") + 4;
			p.button(bx, by, 70, "Copy code", t.text, false, true, () -> Platform.copy(c.userCode()), null);
		}
		p.button(x1 - 10 - 60, by, 60, finished ? "Back" : "Cancel", t.text, false, true, this::onClose, null);
	}

	@Override
	protected void drawOverlay(Gfx g, int mx, int my, float delta) {
		List<Component> tip = hits.tooltipAt(mx, my);
		if (tip != null) g.tooltip(tip, mx, my);
	}

	@Override
	protected boolean click(double x, double y, int button) {
		return button == 0 && hits.click(x, y);
	}
}
