import de.dartvision.neo.domain.BoardImageChangeObservation;
import de.dartvision.neo.domain.BoardImageChangeTracker;
import de.dartvision.neo.domain.BoardLumaSample;
import de.dartvision.neo.domain.BoardLumaSampler;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/** Runs the production luma tracker on pre-rectified development images. */
class BoardRemovalReplay {
    private static final int SAMPLES_PER_STAGE = 3;
    private static final long SAMPLE_INTERVAL_NS = 80_000_000L;

    public static void main(String[] args) throws Exception {
        try (var input = new DataInputStream(new BufferedInputStream(Files.newInputStream(Path.of(args[0]))))) {
            int views = input.readUnsignedShort();
            int stages = input.readUnsignedByte();
            if (views == 0 || stages != 7) throw new IllegalArgumentException("Invalid replay dimensions");
            for (int view = 0; view < views; view++) {
                replay(input, view, stages);
            }
            if (input.read() != -1) throw new IllegalArgumentException("Unexpected trailing replay bytes");
        }
    }

    private static void replay(DataInputStream input, int view, int stages) throws Exception {
        var tracker = new BoardImageChangeTracker();
        int pixels = BoardLumaSampler.SIDE * BoardLumaSampler.SIDE;
        long frameId = 0;
        for (int stage = 0; stage < stages; stage++) {
            byte[] luma = input.readNBytes(pixels);
            if (luma.length != pixels) throw new EOFException("Truncated board luma");
            for (int sample = 0; sample < SAMPLES_PER_STAGE; sample++) {
                frameId++;
                var packet = new BoardLumaSample(1, frameId, frameId * SAMPLE_INTERVAL_NS, luma);
                BoardImageChangeObservation observed = Objects.requireNonNull(tracker.observe(packet));
                System.out.printf("%d\t%d\t%d\t%s\t%d\t%d\t%d\t%d%n",
                        view, stage, sample, observed.getState().name(), observed.getGlobalLumaOffset(),
                        observed.getRegions().size(), observed.getAddedRegions().size(), observed.getRemovedRegions().size());
            }
        }
    }
}
