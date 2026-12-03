import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.DataLine;
import javax.sound.sampled.SourceDataLine;
import javax.swing.*;
import javax.swing.Timer;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

/**
 * Chord Compass - an interactive circle of fifths.
 *
 * Drag the highlighted window around the circle to pick a key, click the outer
 * ring for a major key or the middle ring for a minor key, browse the chords
 * and common progressions, and play them back with a built-in piano or
 * chiptune synthesizer. No external libraries required.
 */
public class ChordCompass {

    // =====================================================================
    //  MUSIC THEORY
    // =====================================================================

    static final String LETTERS = "CDEFGAB";
    static final int[] NAT_PC = {0, 2, 4, 5, 7, 9, 11};
    static final int[] MAJOR = {0, 2, 4, 5, 7, 9, 11};
    static final int[] MINOR = {0, 2, 3, 5, 7, 8, 10};

    static final String[] MAJOR_TYPES = {"Major", "Minor", "Minor", "Major", "Major", "Minor", "Diminished"};
    static final String[] MINOR_TYPES = {"Minor", "Diminished", "Major", "Minor", "Minor", "Major", "Major"};
    static final String[] MAJOR_NUMERALS = {"I", "ii", "iii", "IV", "V", "vi", "vii\u00b0"};
    static final String[] MINOR_NUMERALS = {"i", "ii\u00b0", "III", "iv", "v", "VI", "VII"};

    /** Major keys in circle-of-fifths order, clockwise from the top. */
    static final String[] FIFTHS_MAJOR = {"C", "G", "D", "A", "E", "B", "F#", "Db", "Ab", "Eb", "Bb", "F"};

    record Progression(String name, int[] degrees, boolean majorV) {}

    /** One slot of the progression the user is building: a scale degree (0-6). */
    record Slot(int degree, boolean majorV) {}

    static final int MIN_SLOTS = 2, MAX_SLOTS = 7;

    static final List<Progression> MAJOR_PROGS = List.of(
            new Progression("Pop", new int[]{0, 4, 5, 3}, false),
            new Progression("Classical", new int[]{0, 3, 4, 0}, false),
            new Progression("Emotional", new int[]{5, 3, 0, 4}, false),
            new Progression("Doo-wop", new int[]{0, 5, 3, 4}, false),
            new Progression("Jazz", new int[]{1, 4, 0}, false),
            new Progression("Folk", new int[]{0, 4, 3, 0}, false));

    // In minor keys, "majorV" swaps the minor v chord for a major V (harmonic minor).
    static final List<Progression> MINOR_PROGS = List.of(
            new Progression("Natural Minor", new int[]{0, 5, 2, 6}, false),
            new Progression("Emotional Minor", new int[]{0, 6, 5, 6}, false),
            new Progression("Dark", new int[]{0, 5, 3, 4}, true),
            new Progression("Classical Minor", new int[]{0, 3, 4, 0}, true),
            new Progression("Andalusian", new int[]{0, 6, 5, 4}, true),
            new Progression("Minor Pop", new int[]{0, 2, 6, 5}, false));

    static int pitchClass(String name) {
        int pc = NAT_PC[LETTERS.indexOf(name.charAt(0))];
        for (int i = 1; i < name.length(); i++) {
            if (name.charAt(i) == '#') pc++;
            else if (name.charAt(i) == 'b') pc--;
        }
        return ((pc % 12) + 12) % 12;
    }

    /** Spell a scale correctly (one letter per degree), e.g. F# major contains E#, not F. */
    static String[] spell(String tonic, int[] intervals) {
        int li = LETTERS.indexOf(tonic.charAt(0));
        int tonicPc = pitchClass(tonic);
        String[] out = new String[7];
        for (int d = 0; d < 7; d++) {
            int letter = (li + d) % 7;
            int pc = (tonicPc + intervals[d]) % 12;
            int diff = ((pc - NAT_PC[letter]) % 12 + 12) % 12;
            if (diff > 6) diff -= 12;
            String acc = diff == 1 ? "#" : diff == -1 ? "b" : diff == 2 ? "##" : diff == -2 ? "bb" : "";
            out[d] = LETTERS.charAt(letter) + acc;
        }
        return out;
    }

    static String raise(String n) {
        return n.endsWith("b") ? n.substring(0, n.length() - 1) : n + "#";
    }

    static final class Chord {
        final String numeral, name, quality;
        final String[] notes;
        final int[] pcs;

        Chord(String numeral, String root, String quality, String[] notes) {
            this.numeral = numeral;
            this.quality = quality;
            this.notes = notes;
            String suffix = quality.equals("Minor") ? "m" : quality.equals("Diminished") ? "dim"
                    : quality.equals("Augmented") ? "aug" : "";
            this.name = root + suffix;
            this.pcs = new int[]{pitchClass(notes[0]), pitchClass(notes[1]), pitchClass(notes[2])};
        }

        String notesText() {
            return notes[0] + " \u2013 " + notes[1] + " \u2013 " + notes[2];
        }
    }

    static final class Scale {
        final int pos;
        final boolean minor;
        final String tonic;
        final String[] names;

        Scale(int pos, boolean minor) {
            this.pos = pos;
            this.minor = minor;
            String majorTonic = FIFTHS_MAJOR[pos];
            if (minor) {
                tonic = spell(majorTonic, MAJOR)[5];
                names = spell(tonic, MINOR);
            } else {
                tonic = majorTonic;
                names = spell(tonic, MAJOR);
            }
        }

        String title() {
            return tonic + (minor ? " Minor" : " Major");
        }

        Chord chordFor(int d, boolean majorV) {
            String root = names[d], third = names[(d + 2) % 7], fifth = names[(d + 4) % 7];
            String quality = (minor ? MINOR_TYPES : MAJOR_TYPES)[d];
            String numeral = (minor ? MINOR_NUMERALS : MAJOR_NUMERALS)[d];
            if (minor && majorV && d == 4) {   // harmonic-minor dominant: raise the 7th degree
                third = raise(names[6]);
                quality = "Major";
                numeral = "V";
            }
            return new Chord(numeral, root, quality, new String[]{root, third, fifth});
        }

        List<Chord> chordsFor(Progression p) {
            List<Chord> out = new ArrayList<>();
            for (int d : p.degrees()) out.add(chordFor(d, p.majorV()));
            return out;
        }

        String signature() {
            int sharps = pos <= 6 ? pos : 0;
            int flats = pos > 6 ? 12 - pos : 0;
            if (sharps == 0 && flats == 0) return "No sharps or flats";
            if (sharps > 0) return sharps + (sharps == 1 ? " sharp" : " sharps");
            return flats + (flats == 1 ? " flat" : " flats");
        }
    }

    /** Choose smooth inversions: bass note plus three upper voices per chord. */
    static List<int[]> voice(List<Chord> chords) {
        List<int[]> out = new ArrayList<>();
        int[] prev = null;
        for (Chord c : chords) {
            int bass = 36 + c.pcs[0];
            int[] best = null;
            double bestCost = Double.MAX_VALUE;
            for (int inv = 0; inv < 3; inv++) {
                for (int oct = 0; oct < 3; oct++) {
                    int p0 = c.pcs[inv], p1 = c.pcs[(inv + 1) % 3], p2 = c.pcs[(inv + 2) % 3];
                    int m0 = 48 + p0 + 12 * oct;
                    int m1 = m0 + ((p1 - p0 + 12) % 12);
                    int m2 = m1 + ((p2 - p1 + 12) % 12);
                    double cost = Math.abs((m0 + m1 + m2) / 3.0 - 63) * 0.5;
                    if (m0 < 52 || m2 > 79) cost += 100;
                    if (prev != null) {
                        cost += Math.abs(m0 - prev[1]) + Math.abs(m1 - prev[2]) + Math.abs(m2 - prev[3]);
                    }
                    if (cost < bestCost) {
                        bestCost = cost;
                        best = new int[]{bass, m0, m1, m2};
                    }
                }
            }
            out.add(best);
            prev = best;
        }
        return out;
    }

    // =====================================================================
    //  SYNTHESIZER (piano + chiptune), rendered to a float buffer
    // =====================================================================

    static final class Synth {
        static final int SR = 44100;

        static final class Rendered {
            float[] samples;
            int[] chordStart;
            int chordFrames;
            int loopLen;
        }

        private static final class Mix {
            final float[] buf;
            final boolean wrap;

            Mix(float[] buf, boolean wrap) {
                this.buf = buf;
                this.wrap = wrap;
            }

            void add(int i, double v) {
                if (wrap) i %= buf.length;
                if (i >= 0 && i < buf.length) buf[i] += (float) v;
            }
        }

        static double freq(int midi) {
            return 440.0 * Math.pow(2, (midi - 69) / 12.0);
        }

        static Rendered render(List<int[]> voicings, double bpm, int beats, boolean chip, boolean wrap) {
            int perBeat = (int) Math.round(SR * 60.0 / bpm);
            int chordFrames = perBeat * beats;
            int n = voicings.size();
            int loopLen = chordFrames * n;
            float[] buf = new float[loopLen + (wrap ? 0 : SR)];
            Mix mix = new Mix(buf, wrap);
            int[] starts = new int[n];

            for (int ci = 0; ci < n; ci++) {
                int base = ci * chordFrames;
                starts[ci] = base;
                int[] v = voicings.get(ci);
                if (chip) {
                    chipChord(mix, base, v, perBeat, beats);
                } else {
                    int[] roll = {0, 0, 500, 1000};     // tiny "rolled chord" feel
                    double[] vel = {0.30, 0.20, 0.19, 0.18};
                    for (int k = 0; k < 4; k++) {
                        piano(mix, base + roll[k], chordFrames - roll[k], v[k], vel[k]);
                    }
                }
            }

            float peak = 0;
            for (float s : buf) peak = Math.max(peak, Math.abs(s));
            if (peak > 0) {
                float g = 0.8f / peak;
                for (int i = 0; i < buf.length; i++) buf[i] *= g;
            }
            Rendered r = new Rendered();
            r.samples = buf;
            r.chordStart = starts;
            r.chordFrames = chordFrames;
            r.loopLen = loopLen;
            return r;
        }

        static void piano(Mix m, int start, int hold, int midi, double vel) {
            double f = freq(midi);
            double tau = Math.max(0.7, 3.2 - (midi - 36) * 0.04);
            int rel = (int) (0.5 * SR);
            int len = hold + rel;
            for (int k = 1; k <= 8; k++) {
                double fk = k * f * Math.sqrt(1 + 0.00025 * k * k);   // slight string inharmonicity
                if (fk > SR * 0.45) break;
                double a = vel / Math.pow(k, 1.2);
                double tk = tau / (1 + 0.45 * (k - 1));              // upper partials die faster
                int lim = Math.min(len, (int) (tk * 8 * SR));
                double w = 2 * Math.PI * fk / SR;
                for (int i = 0; i < lim; i++) {
                    double env = Math.exp(-i / (tk * SR));
                    if (i < 120) env *= i / 120.0;
                    if (i > hold) env *= Math.exp(-(i - hold) / (0.07 * SR));
                    m.add(start + i, a * env * Math.sin(w * i));
                }
            }
            Random r = new Random(midi);                             // hammer thump
            double lp = 0;
            for (int i = 0; i < 500; i++) {
                lp += ((r.nextDouble() * 2 - 1) - lp) * 0.25;
                m.add(start + i, lp * vel * 0.25 * Math.exp(-i / 120.0));
            }
        }

        static void chipChord(Mix m, int base, int[] v, int perBeat, int beats) {
            int[] arp = {v[1], v[2], v[3], v[1] + 12};
            int step = perBeat / 4;
            int steps = (perBeat * beats) / step;
            for (int s = 0; s < steps; s++) {
                pulse(m, base + s * step, step, freq(arp[s % 4]), 0.25, 0.17);
            }
            for (int b = 0; b < beats; b++) {
                triangle(m, base + b * perBeat, (int) (perBeat * 0.92), freq(v[0] + 12), 0.38);
            }
            Random r = new Random(base);
            for (int h = 1; h < beats * 2; h += 2) {                 // off-beat noise hats
                int st = base + h * (perBeat / 2);
                for (int i = 0; i < SR / 40; i++) {
                    m.add(st + i, (r.nextDouble() * 2 - 1) * 0.07 * Math.exp(-i / 250.0));
                }
            }
        }

        static void pulse(Mix m, int start, int len, double f, double duty, double amp) {
            double ph = 0, inc = f / SR;
            for (int i = 0; i < len; i++) {
                double env = amp * (1 - 0.5 * i / (double) len);
                if (i < 40) env *= i / 40.0;
                if (len - i < 60) env *= (len - i) / 60.0;
                m.add(start + i, ph < duty ? env : -env);
                ph += inc;
                if (ph >= 1) ph -= 1;
            }
        }

        static void triangle(Mix m, int start, int len, double f, double amp) {
            double ph = 0, inc = f / SR;
            for (int i = 0; i < len; i++) {
                double env = amp;
                if (i < 40) env *= i / 40.0;
                if (len - i < 200) env *= (len - i) / 200.0;
                m.add(start + i, (4 * Math.abs(ph - 0.5) - 1) * env);
                ph += inc;
                if (ph >= 1) ph -= 1;
            }
        }
    }

    /** Streams a rendered buffer to the sound card on a background thread. */
    static final class Playback {
        private final Supplier<Synth.Rendered> source;
        private final boolean loop;
        private final IntConsumer onIndex;
        private final Runnable onEnd;
        private final Consumer<String> onError;
        private volatile boolean stopped;
        private volatile SourceDataLine line;

        Playback(Supplier<Synth.Rendered> source, boolean loop, IntConsumer onIndex,
                 Runnable onEnd, Consumer<String> onError) {
            this.source = source;
            this.loop = loop;
            this.onIndex = onIndex;
            this.onEnd = onEnd;
            this.onError = onError;
        }

        void start() {
            Thread t = new Thread(this::run, "audio-playback");
            t.setDaemon(true);
            t.start();
        }

        void stop() {
            stopped = true;
            SourceDataLine l = line;
            if (l != null) {
                try {
                    l.stop();
                    l.flush();
                    l.close();
                } catch (Exception ignored) {
                }
            }
        }

        private static int chordIndex(Synth.Rendered r, int pos) {
            if (pos >= r.loopLen) return -1;
            int idx = 0;
            for (int i = 0; i < r.chordStart.length; i++) if (r.chordStart[i] <= pos) idx = i;
            return idx;
        }

        private void run() {
            try {
                Synth.Rendered r = source.get();
                if (stopped) return;
                AudioFormat fmt = new AudioFormat(Synth.SR, 16, 1, true, false);
                SourceDataLine l = (SourceDataLine) AudioSystem.getLine(new DataLine.Info(SourceDataLine.class, fmt));
                l.open(fmt, 8192);
                line = l;
                if (stopped) {
                    l.close();
                    return;
                }
                l.start();

                byte[] chunk = new byte[2048];
                long written = 0;
                int lastIdx = -2;
                int total = r.samples.length;
                while (!stopped) {
                    int n = 1024;
                    if (!loop) {
                        if (written >= total) break;
                        n = (int) Math.min(n, total - written);
                    }
                    for (int i = 0; i < n; i++) {
                        int idx = loop ? (int) ((written + i) % r.loopLen) : (int) (written + i);
                        int s = Math.max(-32768, Math.min(32767, (int) (r.samples[idx] * 32767)));
                        chunk[2 * i] = (byte) s;
                        chunk[2 * i + 1] = (byte) (s >> 8);
                    }
                    l.write(chunk, 0, n * 2);
                    written += n;

                    long played = Math.max(0, written - (l.getBufferSize() - l.available()) / 2);
                    int p = loop ? (int) (played % r.loopLen) : (int) played;
                    int ci = chordIndex(r, p);
                    if (ci != lastIdx) {
                        lastIdx = ci;
                        final int fci = ci;
                        SwingUtilities.invokeLater(() -> {
                            if (!stopped) onIndex.accept(fci);
                        });
                    }
                }
                if (!stopped) l.drain();
                l.stop();
                l.close();
                if (!stopped) SwingUtilities.invokeLater(() -> {
                    if (!stopped) onEnd.run();
                });
            } catch (Exception ex) {
                if (!stopped) {
                    String msg = ex.getMessage() == null ? ex.toString() : ex.getMessage();
                    SwingUtilities.invokeLater(() -> onError.accept(msg));
                }
            }
        }
    }

    // =====================================================================
    //  UI STYLE
    // =====================================================================

    // Colours are reassigned by applyTheme(); every component reads them when it paints.
    static Color BG, CARD, INK, MUTED, SOFT_INK, ACCENT, ACCENT_DARK, ACCENT_TEXT,
            HILITE, HOVER, LINE, MID_RING, INNER_RING;
    static boolean dark = false;
    static int accentIndex = 0;

    static final Color[] ACCENTS = {
            new Color(0x8A3FC8), new Color(0x2F6FE0), new Color(0x0F8F85),
            new Color(0x2E8B3E), new Color(0xE0503C), new Color(0xC2377F)};
    static final String[] ACCENT_NAMES = {"Violet", "Blue", "Teal", "Green", "Coral", "Pink"};

    static Color blend(Color a, Color b, double t) {
        return new Color(
                (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * t),
                (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * t),
                (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * t));
    }

    static void applyTheme(boolean isDark, int accent) {
        dark = isDark;
        accentIndex = accent;
        Color a = ACCENTS[accent];
        ACCENT = a;
        ACCENT_DARK = blend(a, Color.BLACK, 0.22);
        if (!isDark) {
            BG = blend(Color.WHITE, a, 0.06);
            CARD = Color.WHITE;
            INK = new Color(0x25222C);
            MUTED = new Color(0x756F80);
            SOFT_INK = new Color(0x575161);
            LINE = blend(Color.WHITE, a, 0.20);
            MID_RING = blend(Color.WHITE, a, 0.07);
            INNER_RING = blend(Color.WHITE, a, 0.14);
            HILITE = blend(Color.WHITE, a, 0.38);
            HOVER = blend(Color.WHITE, a, 0.10);
            ACCENT_TEXT = a;
        } else {
            BG = blend(new Color(0x16141B), a, 0.06);
            CARD = blend(new Color(0x23202B), a, 0.05);
            INK = new Color(0xF2EFF7);
            MUTED = new Color(0xA39DB0);
            SOFT_INK = new Color(0xC9C4D4);
            LINE = blend(new Color(0x3C3746), a, 0.15);
            MID_RING = blend(CARD, BG, 0.55);
            INNER_RING = blend(BG, Color.BLACK, 0.15);
            HILITE = blend(CARD, a, 0.45);
            HOVER = blend(CARD, a, 0.16);
            ACCENT_TEXT = blend(a, Color.WHITE, 0.40);
        }
    }

    static {
        applyTheme(false, 0);
    }

    static final Font BASE = new Font(Font.SANS_SERIF, Font.PLAIN, 14);

    static void quality(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    static void centeredText(Graphics2D g, String s, double cx, double cy) {
        FontMetrics fm = g.getFontMetrics();
        g.drawString(s, (float) (cx - fm.stringWidth(s) / 2.0), (float) (cy + (fm.getAscent() - fm.getDescent()) / 2.0));
    }

    static double angDiff(double a, double b) {
        double d = (((a - b) % 12) + 12) % 12;
        return d > 6 ? d - 12 : d;
    }

    /** Ring segment centred at clockwise-from-top angle a (degrees) with half-width hw. */
    static Shape seg(double cx, double cy, double r0, double r1, double a, double hw) {
        double start = 90 - (a + hw), extent = 2 * hw;
        Path2D p = new Path2D.Double();
        p.append(new Arc2D.Double(cx - r1, cy - r1, 2 * r1, 2 * r1, start, extent, Arc2D.OPEN), false);
        p.append(new Arc2D.Double(cx - r0, cy - r0, 2 * r0, 2 * r0, start + extent, -extent, Arc2D.OPEN), true);
        p.closePath();
        return p;
    }

    // =====================================================================
    //  UI COMPONENTS
    // =====================================================================

    /** The circle of fifths with its draggable key window. */
    static final class CirclePanel extends JPanel {
        interface Listener {
            void select(int pos, boolean minor);
        }

        final Listener listener;
        Scale scale = new Scale(0, false);
        double display = 0, target = 0;
        boolean dragging = false;

        static final String[] MAJ_LABELS = new String[12], MIN_LABELS = new String[12], DIM_LABELS = new String[12];

        static {
            for (int i = 0; i < 12; i++) {
                String[] s = spell(FIFTHS_MAJOR[i], MAJOR);
                MAJ_LABELS[i] = FIFTHS_MAJOR[i];
                MIN_LABELS[i] = s[5] + "m";
                DIM_LABELS[i] = s[6] + "dim";
            }
        }

        CirclePanel(Listener l) {
            this.listener = l;
            setOpaque(false);
            setFocusable(true);
            setPreferredSize(new Dimension(600, 600));
            setMinimumSize(new Dimension(380, 380));

            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    int band = band(e);
                    if (band < 0) return;
                    requestFocusInWindow();
                    dragging = true;
                    boolean m = band == 0 ? false : band == 1 ? true : scale.minor;
                    apply(e, m);
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (dragging) apply(e, scale.minor);
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (!dragging) return;
                    dragging = false;
                    target = scale.pos;
                }

                @Override
                public void mouseMoved(MouseEvent e) {
                    setCursor(band(e) >= 0 ? Cursor.getPredefinedCursor(Cursor.HAND_CURSOR) : Cursor.getDefaultCursor());
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);

            bindKey("LEFT", -1);
            bindKey("RIGHT", 1);
            new Timer(14, e -> tick()).start();
        }

        private void bindKey(String key, int delta) {
            getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), "move" + key);
            getActionMap().put("move" + key, new AbstractAction() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    listener.select(((scale.pos + delta) % 12 + 12) % 12, scale.minor);
                }
            });
        }

        void setScale(Scale s) {
            this.scale = s;
            if (!dragging) target = s.pos;
            repaint();
        }

        private double radius() {
            return Math.min(getWidth(), getHeight()) / 2.0 - 8;
        }

        private int band(MouseEvent e) {
            double dx = e.getX() - getWidth() / 2.0, dy = e.getY() - getHeight() / 2.0;
            double d = Math.hypot(dx, dy), R = radius();
            if (d < 0.30 * R || d > R) return -1;
            return d > 0.72 * R ? 0 : d > 0.48 * R ? 1 : 2;
        }

        private void apply(MouseEvent e, boolean minor) {
            double dx = e.getX() - getWidth() / 2.0, dy = e.getY() - getHeight() / 2.0;
            double ang = Math.toDegrees(Math.atan2(dx, -dy));
            if (ang < 0) ang += 360;
            double p = ang / 30.0;
            target = p;
            int ip = (int) Math.round(p) % 12;
            if (ip != scale.pos || minor != scale.minor) listener.select(ip, minor);
        }

        private void tick() {
            double d = angDiff(target, display);
            if (Math.abs(d) < 0.002) {
                if (display != target % 12) {
                    display = target % 12;
                    repaint();
                }
                return;
            }
            display += d * 0.28;
            display = ((display % 12) + 12) % 12;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            double cx = getWidth() / 2.0, cy = getHeight() / 2.0, R = radius();
            double R0 = 0.30 * R, R1 = 0.48 * R, R2 = 0.72 * R;

            // soft shadow
            g.setColor(new Color(0, 0, 0, 18));
            g.fill(new Ellipse2D.Double(cx - R - 2, cy - R + 4, 2 * R + 4, 2 * R + 4));

            // ring cells
            for (int i = 0; i < 12; i++) {
                double a = 30.0 * i;
                g.setColor(CARD);
                g.fill(seg(cx, cy, R2, R, a, 15));
                g.setColor(MID_RING);
                g.fill(seg(cx, cy, R1, R2, a, 15));
                g.setColor(INNER_RING);
                g.fill(seg(cx, cy, R0, R1, a, 15));
            }

            // highlighted key window (IV - I - V) and its diminished chord
            double a = display * 30.0;
            g.setColor(new Color(HILITE.getRed(), HILITE.getGreen(), HILITE.getBlue(), 215));
            g.fill(seg(cx, cy, R1, R, a, 45));
            g.fill(seg(cx, cy, R0, R1, a, 15));

            // tonic cell
            g.setColor(ACCENT);
            g.fill(scale.minor ? seg(cx, cy, R1, R2, a, 15) : seg(cx, cy, R2, R, a, 15));

            // cell outlines
            g.setStroke(new BasicStroke(1.2f));
            g.setColor(LINE);
            for (int i = 0; i < 12; i++) {
                double ai = 30.0 * i;
                g.draw(seg(cx, cy, R2, R, ai, 15));
                g.draw(seg(cx, cy, R1, R2, ai, 15));
                g.draw(seg(cx, cy, R0, R1, ai, 15));
            }
            g.setStroke(new BasicStroke(2.6f));
            g.setColor(ACCENT);
            g.draw(seg(cx, cy, R1, R, a, 45));
            g.draw(seg(cx, cy, R0, R1, a, 15));

            // labels
            for (int i = 0; i < 12; i++) {
                double th = Math.toRadians(30.0 * i);
                double dist = Math.abs(angDiff(i, display));
                boolean inWindow = dist <= 1.01, isCenter = dist < 0.5;

                drawLabel(g, MAJ_LABELS[i], cx, cy, (R2 + R) / 2, th, (float) Math.max(12, R * 0.085),
                        inWindow, isCenter && !scale.minor);
                drawLabel(g, MIN_LABELS[i], cx, cy, (R1 + R2) / 2, th, (float) Math.max(11, R * 0.068),
                        inWindow, isCenter && scale.minor);
                drawLabel(g, DIM_LABELS[i], cx, cy, (R0 + R1) / 2, th, (float) Math.max(9, R * 0.048),
                        isCenter, false);
            }

            // centre disc
            g.setColor(CARD);
            g.fill(new Ellipse2D.Double(cx - R0, cy - R0, 2 * R0, 2 * R0));
            g.setColor(LINE);
            g.setStroke(new BasicStroke(1.2f));
            g.draw(new Ellipse2D.Double(cx - R0, cy - R0, 2 * R0, 2 * R0));

            g.setColor(MUTED);
            g.setFont(BASE.deriveFont(Font.PLAIN, (float) Math.max(9, R * 0.045)));
            centeredText(g, "CIRCLE OF FIFTHS", cx, cy - R0 * 0.55);
            g.setColor(INK);
            g.setFont(BASE.deriveFont(Font.BOLD, (float) Math.max(14, R * 0.10)));
            centeredText(g, scale.title(), cx, cy - R0 * 0.08);
            g.setColor(MUTED);
            g.setFont(BASE.deriveFont(Font.PLAIN, (float) Math.max(9, R * 0.05)));
            centeredText(g, scale.signature(), cx, cy + R0 * 0.38);
            g.setFont(BASE.deriveFont(Font.PLAIN, (float) Math.max(8, R * 0.038)));
            centeredText(g, "drag to rotate", cx, cy + R0 * 0.72);
            g.dispose();
        }

        private void drawLabel(Graphics2D g, String s, double cx, double cy, double r, double th,
                               float size, boolean bold, boolean onTonic) {
            g.setFont(BASE.deriveFont(bold ? Font.BOLD : Font.PLAIN, size));
            g.setColor(onTonic ? Color.WHITE : bold ? INK : SOFT_INK);
            centeredText(g, s, cx + r * Math.sin(th), cy - r * Math.cos(th));
        }
    }

    interface DragListener {
        void drag(ChordCard src, MouseEvent e, boolean finished);
    }

    /** A chord card: roman numeral, chord name and notes. Click to hear it, drag to build with it. */
    static final class ChordCard extends JComponent {
        String numeral = "", name = "", notes = "";
        boolean active, hover, dragSource, dropHover;
        Slot slot;               // the scale degree this card stands for
        int slotIndex = -1;      // position in the progression, or -1 in the key's chord row
        DragListener dragListener;
        Runnable onRemove;
        final Runnable onClick;
        private Point pressPoint;
        private boolean dragging;

        ChordCard(Runnable onClick) {
            this.onClick = onClick;
            setPreferredSize(new Dimension(88, 84));
            setMinimumSize(new Dimension(60, 84));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    pressPoint = e.getPoint();
                    dragging = false;
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    if (dragListener == null || pressPoint == null) return;
                    if (!dragging && e.getPoint().distance(pressPoint) > 6) dragging = true;
                    if (dragging) dragListener.drag(ChordCard.this, e, false);
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    Point pp = pressPoint;
                    pressPoint = null;
                    if (dragging) {
                        dragging = false;
                        dragListener.drag(ChordCard.this, e, true);
                        return;
                    }
                    if (pp != null && contains(e.getPoint())) {
                        if (onRemove != null && removeRect().contains(pp)) onRemove.run();
                        else ChordCard.this.onClick.run();
                    }
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        Rectangle removeRect() {
            return new Rectangle(getWidth() - 28, 0, 28, 28);
        }

        void set(Chord c) {
            numeral = c.numeral;
            name = c.name;
            notes = c.notesText();
            repaint();
        }

        void setActive(boolean a) {
            if (active != a) {
                active = a;
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            paintCard(g, getWidth(), getHeight(), false);
            g.dispose();
        }

        /** Draws the card; {@code ghost} is the translucent copy that follows the cursor while dragging. */
        void paintCard(Graphics2D g, int w, int h, boolean ghost) {
            boolean on = active && !ghost;
            if (dragSource && !ghost) g.setComposite(AlphaComposite.SrcOver.derive(0.35f));
            RoundRectangle2D rr = new RoundRectangle2D.Double(1, 1, w - 3, h - 3, 18, 18);
            g.setColor(on ? ACCENT : (dropHover && !ghost) ? HILITE : (hover && !ghost) ? HOVER : CARD);
            g.fill(rr);
            g.setColor(on ? ACCENT_DARK : ghost ? ACCENT : dropHover ? ACCENT : hover ? HILITE : LINE);
            g.setStroke(new BasicStroke(ghost ? 2.4f : dropHover ? 3f : 1.5f));
            g.draw(rr);
            g.setFont(BASE.deriveFont(Font.PLAIN, 13f));
            g.setColor(on ? new Color(0xEBD8F7) : MUTED);
            centeredText(g, numeral, w / 2.0, h * 0.24);
            g.setFont(BASE.deriveFont(Font.BOLD, 23f));
            g.setColor(on ? Color.WHITE : INK);
            centeredText(g, name, w / 2.0, h * 0.54);
            g.setFont(BASE.deriveFont(Font.PLAIN, 12f));
            g.setColor(on ? new Color(0xF3E6FB) : ACCENT_TEXT);
            centeredText(g, notes, w / 2.0, h * 0.80);
            if (onRemove != null && hover && !ghost && !dragSource) {   // small x to remove this slot
                g.setColor(on ? Color.WHITE : MUTED);
                g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.draw(new Line2D.Double(w - 19, 9, w - 11, 17));
                g.draw(new Line2D.Double(w - 11, 9, w - 19, 17));
            }
        }
    }

    /** Dashed "+" slot at the end of the progression: drop a chord on it to add it. */
    static final class DropSlot extends JComponent {
        boolean hover;

        DropSlot() {
            setPreferredSize(new Dimension(88, 84));
            setMinimumSize(new Dimension(60, 84));
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            int w = getWidth(), h = getHeight();
            RoundRectangle2D rr = new RoundRectangle2D.Double(1.5, 1.5, w - 4, h - 4, 18, 18);
            if (hover) {
                g.setColor(HOVER);
                g.fill(rr);
            }
            g.setColor(hover ? ACCENT : blend(LINE, MUTED, 0.45));
            g.setStroke(new BasicStroke(hover ? 2.6f : 1.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER,
                    10f, new float[]{6f, 5f}, 0f));
            g.draw(rr);
            g.setColor(hover ? ACCENT_TEXT : MUTED);
            g.setFont(BASE.deriveFont(Font.PLAIN, 30f));
            centeredText(g, "+", w / 2.0, h * 0.42);
            g.setFont(BASE.deriveFont(Font.PLAIN, 11f));
            centeredText(g, "drop to add", w / 2.0, h * 0.74);
            g.dispose();
        }
    }

    /** Transparent overlay (the window's glass pane) that draws the chord being dragged. */
    static final class DragGhost extends JComponent {
        ChordCard src;
        Point pt;

        DragGhost() {
            setOpaque(false);
            setCursor(Cursor.getPredefinedCursor(Cursor.MOVE_CURSOR));
        }

        void update(ChordCard s, Point p) {
            src = s;
            pt = p;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            if (src == null || pt == null) return;
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            int w = src.getWidth(), h = src.getHeight();
            g.translate(pt.x - w / 2, pt.y - h / 2);
            g.setColor(new Color(0, 0, 0, 45));
            g.fill(new RoundRectangle2D.Double(4, 8, w - 3, h - 3, 18, 18));
            g.setComposite(AlphaComposite.SrcOver.derive(0.94f));
            src.paintCard(g, w, h, true);
            g.dispose();
        }
    }

    /** Selectable row in the progression list. */
    static final class ProgRow extends JComponent {
        final String name, numerals;
        final boolean selected;
        boolean hover;

        ProgRow(String name, String numerals, boolean selected, Runnable onClick) {
            this.name = name;
            this.numerals = numerals;
            this.selected = selected;
            setPreferredSize(new Dimension(300, 32));
            setMinimumSize(new Dimension(100, 32));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    onClick.run();
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            int w = getWidth(), h = getHeight();
            if (selected || hover) {
                g.setColor(selected ? HILITE : HOVER);
                g.fill(new RoundRectangle2D.Double(0, 1, w, h - 2, 16, 16));
            }
            g.setColor(INK);
            g.setFont(BASE.deriveFont(selected ? Font.BOLD : Font.PLAIN, 16f));
            g.drawString(name, 14, h / 2f + 6);
            g.setColor(selected ? INK : MUTED);
            g.setFont(BASE.deriveFont(Font.PLAIN, 15f));
            int tw = g.getFontMetrics().stringWidth(numerals);
            g.drawString(numerals, w - tw - 14, h / 2f + 5);
            g.dispose();
        }
    }

    /** Small rounded toggle button. */
    static final class Pill extends JComponent {
        final String text;
        boolean selected;

        Pill(String text, boolean selected, Runnable onClick) {
            this.text = text;
            this.selected = selected;
            setFont(BASE.deriveFont(Font.BOLD, 13f));
            int w = getFontMetrics(getFont()).stringWidth(text) + 30;
            setPreferredSize(new Dimension(w, 32));
            setMinimumSize(new Dimension(w, 32));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    onClick.run();
                }
            });
        }

        void setSelected(boolean s) {
            selected = s;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            RoundRectangle2D rr = new RoundRectangle2D.Double(1, 1, getWidth() - 3, getHeight() - 3, 30, 30);
            g.setColor(selected ? ACCENT : CARD);
            g.fill(rr);
            g.setColor(selected ? ACCENT_DARK : LINE);
            g.setStroke(new BasicStroke(1.4f));
            g.draw(rr);
            g.setFont(getFont());
            g.setColor(selected ? Color.WHITE : INK);
            centeredText(g, text, getWidth() / 2.0, getHeight() / 2.0);
            g.dispose();
        }
    }

    /** Label whose colour follows the current theme. */
    static final class TLabel extends JLabel {
        final boolean muted;

        TLabel(boolean muted) {
            this.muted = muted;
        }

        @Override
        public Color getForeground() {
            return muted ? MUTED : INK;
        }
    }

    /** Round accent-colour picker. */
    static final class Swatch extends JComponent {
        final int idx;

        Swatch(int idx, Runnable onClick) {
            this.idx = idx;
            setPreferredSize(new Dimension(30, 30));
            setMinimumSize(new Dimension(30, 30));
            setToolTipText(ACCENT_NAMES[idx]);
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    onClick.run();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            double cx = getWidth() / 2.0, cy = getHeight() / 2.0;
            g.setColor(ACCENTS[idx]);
            g.fill(new Ellipse2D.Double(cx - 10, cy - 10, 20, 20));
            if (idx == accentIndex) {
                g.setColor(INK);
                g.setStroke(new BasicStroke(2.2f));
                g.draw(new Ellipse2D.Double(cx - 13, cy - 13, 26, 26));
            }
            g.dispose();
        }
    }

    /** Themed horizontal slider. */
    static final class TempoSlider extends JComponent {
        final int min, max;
        int value;
        Runnable onLive = () -> { }, onCommit = () -> { };
        private boolean changed;

        TempoSlider(int min, int max, int value) {
            this.min = min;
            this.max = max;
            this.value = value;
            setPreferredSize(new Dimension(110, 28));
            setMinimumSize(new Dimension(110, 28));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            MouseAdapter ma = new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    changed = false;
                    set(e.getX());
                }

                @Override
                public void mouseDragged(MouseEvent e) {
                    set(e.getX());
                }

                @Override
                public void mouseReleased(MouseEvent e) {
                    if (changed) onCommit.run();
                }
            };
            addMouseListener(ma);
            addMouseMotionListener(ma);
        }

        int getValue() {
            return value;
        }

        private void set(int x) {
            double t = (x - 10.0) / Math.max(1, getWidth() - 20.0);
            int v = (int) Math.round(min + Math.max(0, Math.min(1, t)) * (max - min));
            if (v != value) {
                value = v;
                changed = true;
                repaint();
                onLive.run();
            }
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            double cy = getHeight() / 2.0, w = getWidth() - 20.0;
            double tx = 10 + w * (value - min) / (double) (max - min);
            g.setColor(LINE);
            g.fill(new RoundRectangle2D.Double(10, cy - 3, w, 6, 6, 6));
            g.setColor(ACCENT);
            g.fill(new RoundRectangle2D.Double(10, cy - 3, tx - 10, 6, 6, 6));
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(tx - 9, cy - 9, 18, 18));
            g.setColor(ACCENT);
            g.setStroke(new BasicStroke(2.5f));
            g.draw(new Ellipse2D.Double(tx - 8, cy - 8, 16, 16));
            g.dispose();
        }
    }

    /** Big play / stop button. */
    static final class PlayButton extends JComponent {
        boolean playing, hover;

        PlayButton(Runnable onClick) {
            setPreferredSize(new Dimension(172, 50));
            setMinimumSize(new Dimension(172, 50));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mousePressed(MouseEvent e) {
                    onClick.run();
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    hover = true;
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    hover = false;
                    repaint();
                }
            });
        }

        void setPlaying(boolean p) {
            playing = p;
            repaint();
        }

        @Override
        protected void paintComponent(Graphics g0) {
            Graphics2D g = (Graphics2D) g0.create();
            quality(g);
            int w = getWidth(), h = getHeight();
            g.setColor(hover ? ACCENT_DARK : ACCENT);
            g.fill(new RoundRectangle2D.Double(0, 0, w - 1, h - 1, 24, 24));
            g.setColor(Color.WHITE);
            double ix = 24, iy = h / 2.0;
            if (playing) {
                g.fill(new RoundRectangle2D.Double(ix - 8, iy - 8, 16, 16, 4, 4));
            } else {
                Path2D tri = new Path2D.Double();
                tri.moveTo(ix - 7, iy - 10);
                tri.lineTo(ix + 10, iy);
                tri.lineTo(ix - 7, iy + 10);
                tri.closePath();
                g.fill(tri);
            }
            g.setFont(BASE.deriveFont(Font.BOLD, 17f));
            String t = playing ? "Stop" : "Play Sample";
            g.drawString(t, 50, (float) (iy + 6));
            g.dispose();
        }
    }

    // =====================================================================
    //  APPLICATION
    // =====================================================================

    JFrame frame;
    final JPanel root = new JPanel(new BorderLayout(24, 0));
    final CirclePanel circle;
    final JLabel titleLabel = new TLabel(false);
    final Pill majorPill, minorPill, pianoPill, chipPill, loopPill, lightPill, darkPill, resetPill;
    final Swatch[] swatches = new Swatch[ACCENTS.length];
    final java.util.prefs.Preferences prefs = java.util.prefs.Preferences.userNodeForPackage(ChordCompass.class);
    final ChordCard[] scaleCards = new ChordCard[7];
    final JLabel progHeading = sectionLabel("");
    final JPanel progList = new JPanel(new GridLayout(0, 1, 0, 2));
    final JLabel detailTitle = new TLabel(false);
    final JLabel detailLine = new TLabel(true);
    final JPanel detailCards = new JPanel(new GridLayout(1, 7, 8, 0));
    final PlayButton playButton;
    final TempoSlider tempo = new TempoSlider(60, 180, 100);
    final JLabel tempoLabel = new TLabel(false);

    ChordCard[] progCards = new ChordCard[0];
    final List<Slot> slots = new ArrayList<>();     // the progression being built
    DropSlot dropSlot;
    DragGhost ghost;
    boolean dragActive;
    Scale scale = new Scale(0, false);
    int progIndex = 0;
    boolean chip = false, progPlaying = false;
    Playback playback;

    static JLabel sectionLabel(String text) {
        JLabel l = new TLabel(true);
        l.setText(text);
        l.setFont(BASE.deriveFont(Font.BOLD, 12f));
        l.setForeground(MUTED);
        return l;
    }

    ChordCompass() {
        try {
            applyTheme(prefs.getBoolean("dark", false),
                    Math.max(0, Math.min(ACCENTS.length - 1, prefs.getInt("accent", 0))));
        } catch (Exception ignored) {
        }
        circle = new CirclePanel(this::setKey);
        playButton = new PlayButton(this::togglePlay);
        majorPill = new Pill("Major", true, () -> setKey(scale.pos, false));
        minorPill = new Pill("Minor", false, () -> setKey(scale.pos, true));
        pianoPill = new Pill("Piano", true, () -> setSound(false));
        chipPill = new Pill("Chiptune", false, () -> setSound(true));
        loopPill = new Pill("Loop", false, this::toggleLoop);
        resetPill = new Pill("Reset", false, this::resetToPreset);
        lightPill = new Pill("Light", !dark, () -> setTheme(false, accentIndex));
        darkPill = new Pill("Dark", dark, () -> setTheme(true, accentIndex));
        for (int i = 0; i < swatches.length; i++) {
            final int idx = i;
            swatches[i] = new Swatch(i, () -> setTheme(dark, idx));
        }

        root.setBackground(BG);
        root.setBorder(BorderFactory.createEmptyBorder(16, 22, 16, 26));
        root.add(circle, BorderLayout.CENTER);
        root.add(buildRightPanel(), BorderLayout.EAST);
        root.setPreferredSize(new Dimension(1320, 720));
        resetSlots();
        refresh();
    }

    /** Wrap the content in a window. */
    JFrame createFrame() {
        frame = new JFrame("Chord Compass");
        frame.setContentPane(root);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                stopPlayback();
            }
        });
        frame.setIconImage(makeIcon());
        try {
            Taskbar.getTaskbar().setIconImage(makeIcon());
        } catch (Exception ignored) {
        }
        frame.setMinimumSize(new Dimension(1100, 700));
        frame.pack();
        frame.setLocationRelativeTo(null);
        return frame;
    }

    private JPanel buildRightPanel() {
        JPanel p = new JPanel(new GridBagLayout());
        p.setOpaque(false);
        p.setPreferredSize(new Dimension(690, 600));
        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.NORTHWEST;
        int row = 0;

        // header: scale title + major/minor switch
        titleLabel.setFont(BASE.deriveFont(Font.BOLD, 32f));
        titleLabel.setForeground(INK);
        JPanel switchBox = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        switchBox.setOpaque(false);
        switchBox.add(majorPill);
        switchBox.add(minorPill);
        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(titleLabel, BorderLayout.WEST);
        header.add(switchBox, BorderLayout.EAST);
        c.gridy = row++;
        c.insets = new Insets(0, 0, 10, 0);
        p.add(header, c);

        // chords in key
        c.gridy = row++;
        c.insets = new Insets(0, 2, 6, 0);
        p.add(sectionLabel("CHORDS IN THIS KEY  (click to hear, drag into your progression)"), c);
        JPanel cards = new JPanel(new GridLayout(1, 7, 8, 0));
        cards.setOpaque(false);
        for (int i = 0; i < 7; i++) {
            final int d = i;
            scaleCards[i] = new ChordCard(() -> previewChord(scale.chordFor(d, false), scaleCards[d]));
            scaleCards[i].slot = new Slot(d, false);
            scaleCards[i].dragListener = this::onDrag;
            cards.add(scaleCards[i]);
        }
        c.gridy = row++;
        c.insets = new Insets(0, 0, 14, 0);
        p.add(cards, c);

        // progression list
        c.gridy = row++;
        c.insets = new Insets(0, 2, 6, 0);
        p.add(progHeading, c);
        progList.setOpaque(false);
        c.gridy = row++;
        c.insets = new Insets(0, 0, 14, 0);
        p.add(progList, c);

        // how to play
        detailTitle.setFont(BASE.deriveFont(Font.BOLD, 20f));
        detailTitle.setForeground(INK);
        detailLine.setFont(BASE.deriveFont(Font.PLAIN, 15f));
        detailLine.setForeground(MUTED);
        JPanel titleRow = new JPanel(new BorderLayout());
        titleRow.setOpaque(false);
        titleRow.add(detailTitle, BorderLayout.CENTER);
        titleRow.add(resetPill, BorderLayout.EAST);
        resetPill.setVisible(false);
        JPanel dh = new JPanel(new BorderLayout(0, 2));
        dh.setOpaque(false);
        dh.add(titleRow, BorderLayout.NORTH);
        dh.add(detailLine, BorderLayout.CENTER);
        c.gridy = row++;
        c.insets = new Insets(0, 2, 10, 0);
        p.add(dh, c);

        detailCards.setOpaque(false);
        c.gridy = row++;
        c.insets = new Insets(0, 0, 12, 0);
        p.add(detailCards, c);

        // controls
        tempo.onLive = () -> tempoLabel.setText("Tempo " + tempo.getValue());
        tempo.onCommit = () -> {
            if (progPlaying) startPlayback();
        };
        tempoLabel.setText("Tempo " + tempo.getValue());
        tempoLabel.setFont(BASE.deriveFont(Font.BOLD, 13f));
        tempoLabel.setForeground(INK);
        tempoLabel.setPreferredSize(new Dimension(72, 20));

        JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        controls.setOpaque(false);
        controls.add(playButton);
        controls.add(tempoLabel);
        controls.add(tempo);
        controls.add(pianoPill);
        controls.add(chipPill);
        controls.add(loopPill);
        c.gridy = row++;
        c.insets = new Insets(0, 0, 0, 0);
        p.add(controls, c);

        JPanel themeRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        themeRow.setOpaque(false);
        themeRow.add(sectionLabel("THEME"));
        themeRow.add(lightPill);
        themeRow.add(darkPill);
        themeRow.add(Box.createHorizontalStrut(10));
        for (Swatch sw : swatches) themeRow.add(sw);
        c.gridy = row++;
        c.insets = new Insets(16, 0, 0, 0);
        p.add(themeRow, c);

        c.gridy = row;
        c.insets = new Insets(0, 0, 0, 0);
        c.weighty = 1;
        c.fill = GridBagConstraints.BOTH;
        JPanel filler = new JPanel();
        filler.setOpaque(false);
        p.add(filler, c);
        return p;
    }

    List<Progression> progs() {
        return scale.minor ? MINOR_PROGS : MAJOR_PROGS;
    }

    /** Change the key (position on the circle) and/or mode. */
    void setKey(int pos, boolean minor) {
        boolean modeChanged = minor != scale.minor;
        scale = new Scale(pos, minor);
        if (modeChanged) resetSlots();      // degrees mean different chords in major and minor
        refresh();
    }

    void refresh() {
        stopPlayback();
        circle.setScale(scale);
        titleLabel.setText("Scale: " + scale.title());
        majorPill.setSelected(!scale.minor);
        minorPill.setSelected(scale.minor);
        for (int i = 0; i < 7; i++) scaleCards[i].set(scale.chordFor(i, false));
        progHeading.setText(scale.minor ? "COMMON MINOR PROGRESSIONS" : "COMMON MAJOR PROGRESSIONS");

        progList.removeAll();
        List<Progression> list = progs();
        for (int i = 0; i < list.size(); i++) {
            final int idx = i;
            Progression pr = list.get(i);
            progList.add(new ProgRow(pr.name(), numeralText(pr), i == progIndex, () -> {
                progIndex = idx;
                resetSlots();
                refresh();
            }));
        }
        progList.revalidate();
        progList.repaint();
        refreshDetail();
    }

    String numeralText(Progression pr) {
        StringBuilder sb = new StringBuilder();
        for (Chord ch : scale.chordsFor(pr)) {
            if (sb.length() > 0) sb.append(" \u2013 ");
            sb.append(ch.numeral);
        }
        return sb.toString();
    }

    // ---- the progression being built -----------------------------------

    /** Fill the slots from the currently selected preset progression. */
    void resetSlots() {
        slots.clear();
        Progression pr = progs().get(progIndex);
        for (int d : pr.degrees()) slots.add(new Slot(d, pr.majorV() && d == 4));
    }

    boolean isEdited() {
        Progression pr = progs().get(progIndex);
        if (pr.degrees().length != slots.size()) return true;
        for (int i = 0; i < slots.size(); i++) {
            int d = pr.degrees()[i];
            if (slots.get(i).degree() != d || slots.get(i).majorV() != (pr.majorV() && d == 4)) return true;
        }
        return false;
    }

    List<Chord> slotChords() {
        List<Chord> out = new ArrayList<>();
        for (Slot sl : slots) out.add(scale.chordFor(sl.degree(), sl.majorV()));
        return out;
    }

    void refreshDetail() {
        Progression pr = progs().get(progIndex);
        List<Chord> chords = slotChords();
        boolean edited = isEdited();
        detailTitle.setText(edited ? "Your progression  (based on " + pr.name() + ")"
                : "How to play: " + pr.name() + " progression");
        resetPill.setVisible(edited);
        StringBuilder nums = new StringBuilder(), names = new StringBuilder();
        for (Chord ch : chords) {
            if (nums.length() > 0) {
                nums.append(" \u2013 ");
                names.append(" \u2013 ");
            }
            nums.append(ch.numeral);
            names.append(ch.name);
        }
        detailLine.setText(nums + "   in " + scale.title() + "   =   " + names);

        detailCards.removeAll();
        progCards = new ChordCard[slots.size()];
        for (int i = 0; i < slots.size(); i++) {
            progCards[i] = makeSlotCard(i);
            detailCards.add(progCards[i]);
        }
        int used = slots.size();
        if (used < MAX_SLOTS) {
            dropSlot = new DropSlot();
            detailCards.add(dropSlot);
            used++;
        } else {
            dropSlot = null;
        }
        for (; used < 7; used++) {                    // keep the same grid as the chord row above
            JPanel spacer = new JPanel();
            spacer.setOpaque(false);
            detailCards.add(spacer);
        }
        detailCards.revalidate();
        detailCards.repaint();
    }

    private ChordCard makeSlotCard(int i) {
        Slot sl = slots.get(i);
        Chord ch = scale.chordFor(sl.degree(), sl.majorV());
        final ChordCard[] holder = new ChordCard[1];
        holder[0] = new ChordCard(() -> previewChord(ch, holder[0]));
        holder[0].set(ch);
        holder[0].slot = sl;
        holder[0].slotIndex = i;
        holder[0].dragListener = this::onDrag;
        if (slots.size() > MIN_SLOTS) holder[0].onRemove = () -> removeSlot(i);
        return holder[0];
    }

    /** Called after the slots change: redraw, and restart playback if it was running. */
    private void afterEdit(boolean wasPlaying) {
        refreshDetail();
        if (wasPlaying) startPlayback();
    }

    void removeSlot(int i) {
        if (slots.size() <= MIN_SLOTS) return;
        boolean wasPlaying = progPlaying;
        slots.remove(i);
        afterEdit(wasPlaying);
    }

    void resetToPreset() {
        boolean wasPlaying = progPlaying;
        resetSlots();
        afterEdit(wasPlaying);
    }

    // ---- click-and-drag ---------------------------------------------------

    private JComponent dropTargetAt(Point rootPt, ChordCard src) {
        List<JComponent> candidates = new ArrayList<>();
        for (ChordCard c : progCards) if (c != null && c != src) candidates.add(c);
        if (dropSlot != null) candidates.add(dropSlot);
        for (JComponent c : candidates) {
            Point p = SwingUtilities.convertPoint(root, rootPt, c);
            if (new Rectangle(-4, -4, c.getWidth() + 8, c.getHeight() + 8).contains(p)) return c;
        }
        return null;
    }

    void onDrag(ChordCard src, MouseEvent e, boolean finished) {
        Point rootPt = SwingUtilities.convertPoint(src, e.getPoint(), root);
        JComponent target = dropTargetAt(rootPt, src);
        if (!finished) {
            if (!dragActive) {
                dragActive = true;
                src.dragSource = true;
                src.repaint();
                JRootPane rp = SwingUtilities.getRootPane(root);
                if (rp != null) {
                    if (ghost == null) ghost = new DragGhost();
                    if (rp.getGlassPane() != ghost) rp.setGlassPane(ghost);
                    ghost.setVisible(true);
                }
            }
            if (ghost != null && ghost.getParent() != null) {
                ghost.update(src, SwingUtilities.convertPoint(src, e.getPoint(), ghost));
            }
            for (ChordCard c : progCards) {
                boolean h = c == target;
                if (c != null && c.dropHover != h) {
                    c.dropHover = h;
                    c.repaint();
                }
            }
            if (dropSlot != null && dropSlot.hover != (dropSlot == target)) {
                dropSlot.hover = dropSlot == target;
                dropSlot.repaint();
            }
        } else {
            dragActive = false;
            src.dragSource = false;
            src.repaint();
            if (ghost != null) {
                ghost.update(null, null);
                ghost.setVisible(false);
            }
            for (ChordCard c : progCards) if (c != null) c.dropHover = false;
            if (dropSlot != null) dropSlot.hover = false;
            if (target != null) applyDrop(src, target);
        }
    }

    void applyDrop(ChordCard src, JComponent target) {
        boolean wasPlaying = progPlaying;
        if (target instanceof ChordCard t) {
            if (src.slotIndex < 0) slots.set(t.slotIndex, new Slot(src.slot.degree(), false));   // replace
            else if (src.slotIndex != t.slotIndex) Collections.swap(slots, src.slotIndex, t.slotIndex);
            else return;
        } else if (target instanceof DropSlot && slots.size() < MAX_SLOTS) {
            if (src.slotIndex < 0) slots.add(new Slot(src.slot.degree(), false));                // append
            else slots.add(slots.remove(src.slotIndex));                                           // move to end
        } else {
            return;
        }
        afterEdit(wasPlaying);
    }

    void setTheme(boolean isDark, int accent) {
        applyTheme(isDark, accent);
        try {
            prefs.putBoolean("dark", isDark);
            prefs.putInt("accent", accent);
        } catch (Exception ignored) {
        }
        root.setBackground(BG);
        lightPill.setSelected(!isDark);
        darkPill.setSelected(isDark);
        root.repaint();
        if (frame != null) {
            frame.setIconImage(makeIcon());
        }
    }

    void toggleLoop() {
        loopPill.setSelected(!loopPill.selected);
        if (progPlaying) startPlayback();
    }

    void setSound(boolean chiptune) {
        chip = chiptune;
        pianoPill.setSelected(!chiptune);
        chipPill.setSelected(chiptune);
        if (progPlaying) startPlayback();
    }

    // ---- playback ------------------------------------------------------

    void togglePlay() {
        if (progPlaying) stopPlayback();
        else startPlayback();
    }

    void stopPlayback() {
        if (playback != null) {
            playback.stop();
            playback = null;
        }
        progPlaying = false;
        for (ChordCard cc : scaleCards) cc.setActive(false);
        for (ChordCard cc : progCards) if (cc != null) cc.setActive(false);
        playButton.setPlaying(false);
    }

    void startPlayback() {
        stopPlayback();
        List<Chord> chords = slotChords();
        List<int[]> voicing = voice(chords);
        double bpm = tempo.getValue();
        boolean useChip = chip, loop = loopPill.selected;
        progPlaying = true;
        playButton.setPlaying(true);
        playback = new Playback(
                () -> Synth.render(voicing, bpm, 4, useChip, loop), loop,
                idx -> {
                    for (int i = 0; i < progCards.length; i++) progCards[i].setActive(i == idx);
                },
                this::stopPlayback,
                this::audioError);
        playback.start();
    }

    void previewChord(Chord chord, ChordCard card) {
        stopPlayback();
        List<int[]> voicing = voice(List.of(chord));
        boolean useChip = chip;
        card.setActive(true);
        playback = new Playback(
                () -> Synth.render(voicing, 100, 3, useChip, false), false,
                idx -> card.setActive(idx == 0),
                this::stopPlayback,
                this::audioError);
        playback.start();
    }

    void audioError(String msg) {
        stopPlayback();
        JOptionPane.showMessageDialog(root,
                "Couldn't open the audio output.\n" + msg,
                "Audio problem", JOptionPane.WARNING_MESSAGE);
    }

    static Image makeIcon() {
        return makeIcon(128);
    }

    /** The app icon, drawn at any size (also used to generate packaging/icon.* files). */
    static BufferedImage makeIcon(int size) {
        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        quality(g);
        g.scale(size / 128.0, size / 128.0);
        Color purple = new Color(0x8A3FC8), dark = new Color(0x5E2391), tint = new Color(0xD9B8F0);
        g.setColor(purple);
        g.fill(new RoundRectangle2D.Double(4, 4, 120, 120, 30, 30));
        double cx = 64, cy = 64, r0 = 22, r1 = 50;
        Area ring = new Area(new Ellipse2D.Double(cx - r1, cy - r1, 2 * r1, 2 * r1));
        ring.subtract(new Area(new Ellipse2D.Double(cx - r0, cy - r0, 2 * r0, 2 * r0)));
        g.setColor(Color.WHITE);
        g.fill(ring);
        g.setColor(tint);
        g.fill(seg(cx, cy, r0, r1, 0, 45));            // the three-key window
        g.setColor(dark);
        g.fill(seg(cx, cy, r0, r1, 0, 15));            // the chosen key
        g.setColor(new Color(0xB48BD6));
        g.setStroke(new BasicStroke(1.4f));
        for (int i = 0; i < 12; i++) {
            double t = Math.toRadians(15 + 30.0 * i);
            g.draw(new Line2D.Double(cx + r0 * Math.sin(t), cy - r0 * Math.cos(t),
                    cx + r1 * Math.sin(t), cy - r1 * Math.cos(t)));
        }
        g.dispose();
        return img;
    }

    public static void main(String[] args) {
        System.setProperty("apple.awt.application.name", "Chord Compass");
        System.setProperty("apple.laf.useScreenMenuBar", "true");
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            } catch (Exception ignored) {
            }
            ChordCompass app = new ChordCompass();
            app.createFrame().setVisible(true);
        });
    }
}
