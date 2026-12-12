import com.sun.media.sound.AudioSynthesizer;
import javax.sound.midi.*;
import javax.sound.sampled.*;
import java.nio.file.*;
import java.util.*;

public final class Orchestra {
    public static void main(String[] args) throws Exception {
        Soundbank bank = MidiSystem.getSoundbank(Path.of(args[0]).toFile());
        var format = new AudioFormat(44100, 16, 2, true, false);
        for (int i = 1; i < args.length; i++) {
            var score = Path.of(args[i]);
            try (var instrument = (AudioSynthesizer) MidiSystem.getSynthesizer();
                 var audio = instrument.openStream(format, Map.of("interpolation", "cubic", "auto gain control", false, "load default soundbank", false))) {
                if (!instrument.loadAllInstruments(bank)) throw new IllegalStateException("Sound bank");
                var receiver = instrument.getReceiver();
                var lines = Files.readAllLines(score);
                long frames = Math.round(Double.parseDouble(lines.getFirst()) * 44100);
                for (var event : lines.subList(1, lines.size())) {
                    String[] e = event.split(" ");
                    var message = new ShortMessage(Integer.parseInt(e[1]), Integer.parseInt(e[2]), Integer.parseInt(e[3]), Integer.parseInt(e[4]));
                    receiver.send(message, Long.parseLong(e[0]));
                }
                var output = score.resolveSibling(score.getFileName() + ".wav");
                AudioSystem.write(new AudioInputStream(audio, format, frames), AudioFileFormat.Type.WAVE, output.toFile());
                System.out.println(score.getFileName());
            }
        }
    }
}
