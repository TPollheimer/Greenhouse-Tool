package at.tpollheimer.greenhousetool;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

final class TestFiles {
	private TestFiles() {
	}

	static JsonObject json(String name) {
		try (InputStream in = TestFiles.class.getResourceAsStream("/" + name)) {
			if (in == null) throw new IllegalStateException("missing test file " + name);
			return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
		} catch (java.io.IOException e) {
			throw new IllegalStateException(e);
		}
	}
}
