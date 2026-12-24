package at.tpollheimer.greenhousetool.mouse;

import java.io.IOException;

/** The Kone Aimo's profiles: the real mouse ({@link KoneAimo}) or a stand-in for tests ({@link FakeAimo}). 5 profiles, 0–4. */
public interface AimoDevice extends AutoCloseable {
	int PROFILES = 5;

	String node();

	AimoSettings readSettings(int profile) throws IOException;

	AimoButtons readButtons(int profile) throws IOException;

	/** A finished report 6 (with its checksum). */
	void writeSettings(int profile, byte[] report) throws IOException;

	void writeButtons(int profile, byte[] report) throws IOException;

	int activeProfile() throws IOException;

	void setActiveProfile(int profile) throws IOException;

	@Override
	void close();
}
