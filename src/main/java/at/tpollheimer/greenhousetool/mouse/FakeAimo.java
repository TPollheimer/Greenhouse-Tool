package at.tpollheimer.greenhousetool.mouse;

import java.io.IOException;

/**
 * A Kone Aimo in memory, for tests and the screenshots: 5 profiles with plausible settings and the factory button
 * layout. Writes are checked like the real mouse would need them (report id, profile, checksum).
 */
public final class FakeAimo implements AimoDevice {
	private final byte[][] settings = new byte[PROFILES][], buttons = new byte[PROFILES][];
	private int active;
	/** Tests: the next write is stored changed (to see the read-back check catch it). */
	public boolean mangleNextWrite;
	public int writes;

	public FakeAimo() {
		int[] colors = {0xFF0000, 0x00FF66, 0x2255FF, 0xFFAA00, 0xCC33FF};
		for (int p = 0; p < PROFILES; p++) {
			byte[] r = new byte[AimoSettings.LENGTH];
			r[0] = 6;
			r[1] = (byte) AimoSettings.LENGTH;
			r[2] = (byte) p;
			AimoSettings s = new AimoSettings(r);
			s.setDpi(new int[] {400, 800, 1200, 1600, 3200}, true, true);
			s.setActiveStage(1);
			s.setPollingHz(1000);
			s.setEffect(1);
			s.setEffectSpeed(5);
			s.setBrightness(255);
			for (String zone : AimoSettings.ZONES.keySet()) s.setColor(zone, colors[p]);
			settings[p] = s.finish();
			byte[] b = new byte[AimoButtons.LENGTH];
			b[0] = 7;
			b[1] = (byte) AimoButtons.LENGTH;
			b[2] = (byte) p;
			int[] normal = {1, 2, 3, 9, 10, 13, 14, 7, 8, AimoButtons.EASY_SHIFT, 21, 22};
			int[] shifted = {1, 2, 35, 33, 34, 38, 39, 17, 18, AimoButtons.EASY_SHIFT, 20, 37};
			for (int i = 0; i < 12; i++) {
				b[3 + 3 * i] = (byte) normal[i];
				b[3 + 3 * (i + 12)] = (byte) shifted[i];
			}
			buttons[p] = b;
		}
	}

	@Override
	public String node() {
		return "/dev/hidraw-test";
	}

	@Override
	public AimoSettings readSettings(int profile) {
		return new AimoSettings(settings[profile].clone());
	}

	@Override
	public AimoButtons readButtons(int profile) {
		return new AimoButtons(buttons[profile].clone());
	}

	@Override
	public void writeSettings(int profile, byte[] report) throws IOException {
		if (report.length != AimoSettings.LENGTH || report[0] != 6 || report[2] != profile) throw new IOException("bad settings report");
		if (AimoSettings.checksum(report) != ((report[124] & 0xFF) | (report[125] & 0xFF) << 8)) throw new IOException("bad checksum");
		settings[profile] = mangle(report.clone());
		writes++;
	}

	@Override
	public void writeButtons(int profile, byte[] report) throws IOException {
		if (report.length != AimoButtons.LENGTH || report[0] != 7 || report[2] != profile) throw new IOException("bad buttons report");
		buttons[profile] = mangle(report.clone());
		writes++;
	}

	private byte[] mangle(byte[] r) {
		if (mangleNextWrite) {
			mangleNextWrite = false;
			r[10] ^= 0x01;
		}
		return r;
	}

	@Override
	public int activeProfile() {
		return active;
	}

	@Override
	public void setActiveProfile(int profile) {
		active = profile;
	}

	@Override
	public void close() {
	}
}
