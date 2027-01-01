package org.ymxr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.sound.sampled.AudioSystem;
import org.junit.jupiter.api.Test;

/** The examples and the measurements published with YMXR 1.0. */
final class StoryTest {
    private static void check(String file, String... phrases) throws IOException {
        String text = Files.readString(Path.of(file)).replaceAll("\\s+", " ");
        for (String phrase : phrases) {
            assertTrue(text.contains(phrase), () -> file + " lacks " + phrase);
        }
    }

    @Test
    void shapeTable() throws IOException {
        check("story.md", "four envelope shapes", "down, up, up, down",
                "two complete ramps", "next shape is 12 again");
        check("doc/story/shape-table.json", "[[1,8],[2,12],[0,12],[1,8]]",
                "[-128,0,128]", "\"period\": " + (32 * 65536), "\"octave\": 128",
                "\"count\": [50,-99,100,-99]");
        check("doc/story/shape-table.svg", "periods 8, 4, 16 and 8");
    }

    @Test
    void recordings() throws Exception {
        for (String kind : new String[]{"tone", "shape"}) {
            String file = "doc/story/" + kind + "-table";
            check("story.md", file + ".json", file + ".svg", file + ".wav");
            check(file + ".json", "\"rate\": 50", "\"rows\": 200",
                    "\"detune\": [2,-49,1,-49,2,-49,1,-49]");
            try (var audio = AudioSystem.getAudioInputStream(Path.of(file + ".wav").toFile())) {
                int rate = 44100;
                assertEquals(rate, audio.getFormat().getSampleRate());
                assertEquals(1, audio.getFormat().getChannels());
                assertEquals(16, audio.getFormat().getSampleSizeInBits());
                assertEquals(4L * rate, audio.getFrameLength());
                var samples = ByteBuffer.wrap(audio.readAllBytes()).order(ByteOrder.LITTLE_ENDIAN);
                // Count zero crossings away from the changes between sounds.
                int[] crossings = new int[4];
                for (int i = 0; i < crossings.length; i++) {
                    int start = i * rate + rate / 10;
                    int end = (i + 1) * rate - rate / 10;
                    for (int j = start; j < end; j++) {
                        if ((samples.getShort(2 * j) < 0) != (samples.getShort(2 * j + 2) < 0)) {
                            crossings[i]++;
                        }
                    }
                }
                // Both examples gain crossings with depth and lose them an octave down.
                for (int i : new int[]{0, 2}) {
                    assertTrue(crossings[i] > 0 && crossings[i + 1] > crossings[i], file);
                }
                assertTrue(crossings[0] > crossings[2] && crossings[1] > crossings[3], file);
            }
        }
    }

    @Test
    void toneTable() throws IOException {
        check("story.md", "each column spans 128 tone steps",
                "change `[-128,0,128]` to `[-8,0,8]`");
        check("doc/story/tone-table.json", "[1,2,2,1,1,0,0,1]", "[-128,0,128]",
                "\"period\": " + (256 * 65536), "\"octave\": 128");
        check("doc/story/tone-table.svg", ">12211001</text>", "128 tone steps per column");
    }

    @Test
    void releaseFigures() throws IOException {
        // The linked tables are those of 1.0, independent of the working tree.
        check("story.md", "50 frames a second we have 20 milliseconds",
                "32 cycles in that case, 56 for one register and 80 for both",
                "Over 800 frames, 156 of 187 first ramps", "it was 1 of 270",
                "longest play call fell from 3,072 to 822 cycles",
                "from 1,189 to 1,987 cycles, including 1,662 in the main loop",
                "[3,000 frames][cycles]", "SNDH files came to 139,034 bytes",
                "all twelve subtunes came to 54,582 bytes",
                "one tune at a time needed 28,718 bytes in RAM");
    }
}
