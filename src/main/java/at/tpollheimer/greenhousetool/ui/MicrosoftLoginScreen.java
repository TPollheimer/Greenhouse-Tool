package at.tpollheimer.greenhousetool.ui;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;

import at.tpollheimer.greenhousetool.accounts.AccountStore;
import at.tpollheimer.greenhousetool.accounts.MicrosoftAuth;
import at.tpollheimer.greenhousetool.accounts.SessionSwitcher;

/**
 * Microsoft sign-in with a device code: open microsoft.com/link in your browser, enter the code, sign in.
 * The game never sees your password.
 */
public class MicrosoftLoginScreen extends Screen {
	private final AccountsScreen parent;
	private final List<Ui.Hit> hits = new ArrayList<>();
	private volatile boolean cancelled;
	private volatile MicrosoftAuth.DeviceCode code;
	private volatile String status = "Asking Microsoft for a code…";
	private volatile int statusColor = Ui.DIM;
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
				statusColor = Ui.GREEN_TEXT;
				finished = true;
			} catch (Exception e) {
				status = "Sign-in failed: " + AccountsScreen.message(e);
				statusColor = Ui.RED;
				finished = true;
			}
		}, SessionSwitcher.EXECUTOR);
	}

	@Override
	public void onClose() {
		cancelled = true;
		Minecraft.getInstance().gui.setScreen(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		hits.clear();
		int w = Math.min(360, width - 20);
		int x0 = (width - w) / 2, x1 = x0 + w;
		int h = 150;
		int y0 = (height - h) / 2, y1 = y0 + h;
		Ui.panel(g, x0, y0, x1, y1);
		g.text(font, "Add Microsoft account", x0 + 8, y0 + 7, 0xFFFFFFFF, true);
		int y = y0 + 24;
		MicrosoftAuth.DeviceCode c = code;
		if (c != null && !finished) {
			g.text(font, "1. Open " + c.verificationUri(), x0 + 10, y, Ui.TEXT, false);
			y += 12;
			g.text(font, "2. Enter this code and sign in:", x0 + 10, y, Ui.TEXT, false);
			y += 14;
			g.pose().pushMatrix();
			g.pose().translate((x0 + x1) / 2f - font.width(c.userCode()), y);
			g.pose().scale(2f, 2f);
			g.text(font, c.userCode(), 0, 0, Ui.GOLD, true);
			g.pose().popMatrix();
			y += 24;
		}
		for (FormattedCharSequence line : Ui.wrap(font, status, w - 20)) {
			g.text(font, line, x0 + 10, y, statusColor, false);
			y += 10;
		}

		int by = y1 - 20;
		int bx = x0 + 8;
		if (c != null && !finished) {
			bx += Ui.button(g, font, hits, bx, by, 70, "Open link", Ui.GREEN, true, mx, my, () -> Util.getPlatform().openUri(c.verificationUri()), "Opens the Microsoft page in your browser") + 4;
			Ui.button(g, font, hits, bx, by, 70, "Copy code", Ui.TEXT, true, mx, my, () -> Minecraft.getInstance().keyboardHandler.setClipboard(c.userCode()), null);
		}
		Ui.button(g, font, hits, x1 - 8 - 60, by, 60, finished ? "Back" : "Cancel", Ui.TEXT, true, mx, my, this::onClose, null);

		super.extractRenderState(g, mx, my, delta);
		for (Ui.Hit hit : hits) {
			if (hit.tooltip() != null && hit.contains(mx, my)) {
				g.setComponentTooltipForNextFrame(font, hit.tooltip(), mx, my);
				break;
			}
		}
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
	public boolean isPauseScreen() {
		return false;
	}
}
