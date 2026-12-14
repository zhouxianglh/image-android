import javax.sound.sampled.*;
import java.io.File;
import java.io.IOException;

/** Generates a short sine-wave WAV file used to verify slideshow background music. */
public class MakeTestAudio {
    public static void main(String[] args) throws IOException {
        File out = new File(args[0]);
        AudioFormat format = new AudioFormat(44100f, 16, 1, true, false);
        byte[] buffer = new byte[(int) (44100 * 4)]; // 4 seconds
        for (int i = 0; i < buffer.length / 2; i++) {
            double t = i / 44100.0;
            double value = Math.sin(2 * Math.PI * 440 * t) * 0.4;
            short s = (short) (value * Short.MAX_VALUE);
            buffer[i * 2] = (byte) (s & 0xff);
            buffer[i * 2 + 1] = (byte) ((s >> 8) & 0xff);
        }
        AudioInputStream stream = new AudioInputStream(
                new java.io.ByteArrayInputStream(buffer), format, buffer.length / 2);
        AudioSystem.write(stream, AudioFileFormat.Type.WAVE, out);
        System.out.println("wrote " + out.getAbsolutePath() + " " + out.length() + " bytes");
    }
}
