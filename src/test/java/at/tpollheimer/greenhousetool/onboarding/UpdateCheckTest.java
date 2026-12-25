package at.tpollheimer.greenhousetool.onboarding;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class UpdateCheckTest {
	private static String release(String tag, String... jars) {
		StringBuilder b = new StringBuilder("{\"tag_name\":\"" + tag + "\",\"assets\":[");
		for (int i = 0; i < jars.length; i++) b.append(i == 0 ? "" : ",").append("{\"name\":\"").append(jars[i]).append("\"}");
		return b.append("]}").toString();
	}

	@Test
	void onlyANewerOneWithAJarForThisMinecraft() {
		String r = release("v1.23.0", "greenhouse-tool-1.23.0+26.2.jar", "greenhouse-tool-1.23.0+26.3.jar");
		assertEquals("1.23.0", UpdateCheck.newer(r, "1.22.0+26.3"));
		assertEquals("1.23.0", UpdateCheck.newer(r, "1.9.5+26.2"));
		assertNull(UpdateCheck.newer(r, "1.23.0+26.3"));
		assertNull(UpdateCheck.newer(r, "1.24.0+26.3"));
		assertNull(UpdateCheck.newer(r, "1.22.0+27.1"), "no jar for that Minecraft");
		assertNull(UpdateCheck.newer(release("v1.23.0"), "1.22.0+26.3"), "jars not up yet");
		assertNull(UpdateCheck.newer(release("v1.23.0", "greenhouse-tool-1.21.0+26.3.jar"), "1.22.0+26.3"), "wrong jars");
		assertNull(UpdateCheck.newer(r, "dev"));
		assertNull(UpdateCheck.newer("<html>", "1.22.0+26.3"));
	}
}
