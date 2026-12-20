package at.tpollheimer.greenhousetool;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import at.tpollheimer.greenhousetool.meme.FrameClip;

class FrameClipTest {
	@TempDir
	Path dir;

	/** Two 4x2 frames: frame 0 has one red row and a hole, frame 1 is empty. */
	private static BufferedImage sheet() {
		BufferedImage img = new BufferedImage(8, 2, BufferedImage.TYPE_INT_ARGB);
		for (int x = 0; x < 4; x++) img.setRGB(x, 0, 0xFFFF0000);
		img.setRGB(0, 1, 0xFF00FF00);
		img.setRGB(2, 1, 0xFF00FF00); // x=1 stays transparent: two separate runs
		return img;
	}

	@Test
	void loadsAStripAndMergesRuns() throws Exception {
		ImageIO.write(sheet(), "png", dir.resolve("cat.png").toFile());
		Files.writeString(dir.resolve("cat.json"), "{\"frames\":2,\"fps\":10,\"width\":4,\"height\":2}");
		FrameClip c = FrameClip.load(dir, "cat");
		assertNotNull(c);
		assertEquals(2, c.frames);
		assertEquals(3, c.runCount(0), "one red run + two green pixels");
		assertEquals(0, c.runCount(1));
		assertEquals(0, c.frameAt(50));
		assertEquals(1, c.frameAt(150));
		assertEquals(0, c.frameAt(250), "loops");
	}

	@Test
	void missingFilesMeanNoClip() throws Exception {
		assertNull(FrameClip.load(dir, "cat"));
		assertEquals(0, FrameClip.loadAll(dir.resolve("chaos")).size());
	}
}
