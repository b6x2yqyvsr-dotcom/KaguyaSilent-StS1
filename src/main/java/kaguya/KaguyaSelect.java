package kaguya;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.evacipated.cardcrawl.modthespire.lib.SpirePatch;
import com.evacipated.cardcrawl.modthespire.lib.SpirePostfixPatch;
import com.evacipated.cardcrawl.modthespire.lib.SpirePrefixPatch;
import com.megacrit.cardcrawl.characters.TheSilent;
import com.megacrit.cardcrawl.screens.charSelect.CharacterOption;
import com.megacrit.cardcrawl.screens.charSelect.CharacterSelectScreen;
import com.megacrit.cardcrawl.screens.mainMenu.MainMenuScreen;

import java.io.InputStream;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;
import java.util.zip.InflaterInputStream;

/**
 * Kaguya Silent skin: player-provided frame clip, exactly like the LieRen mod.
 *
 * <p>Frames are 1920x1200 RGB565, the size the stock backdrop slot expects, and the texture is
 * handed to {@code CharacterSelectScreen.bgCharImg} so the game draws it with its own layout.</p>
 */
public final class KaguyaSelect {
    private static final Pixmap.Format FORMAT = Pixmap.Format.RGB565;
    private static Texture stockBackdrop;

    private static Clip clip;
    private static boolean failed;
    private static boolean playing;
    private static double framePosition;


    private KaguyaSelect() {
    }

    @SpirePatch(clz = CharacterSelectScreen.class, method = "render", paramtypez = {SpriteBatch.class})
    public static class BackgroundPatch {
        @SpirePrefixPatch
        public static void prefix(CharacterSelectScreen screen, SpriteBatch sb) {
            stockBackdrop = screen.bgCharImg;
            try {
                drawBackdrop(screen, sb);
            } catch (Throwable error) {
                failed = true;
                System.err.println("[Kaguya] Select backdrop disabled: " + error);
            }
        }
        @SpirePostfixPatch
        public static void restore(CharacterSelectScreen screen, SpriteBatch sb) {
            if (screen.bgCharImg == null || (clip != null && screen.bgCharImg == clip.texture)) {
                screen.bgCharImg = stockBackdrop;
            }
        }
    }

    @SpirePatch(clz = CharacterSelectScreen.class, method = "open", paramtypez = {boolean.class})
    public static class RestartPatch {
        @SpirePostfixPatch
        public static void restart() {
            playing = false;
            framePosition = 0;
        }
    }

    @SpirePatch(clz = MainMenuScreen.class, method = "render", paramtypez = {SpriteBatch.class})
    public static class ReleasePatch {
        @SpirePrefixPatch
        public static void release(MainMenuScreen screen, SpriteBatch sb) {
            if (screen.screen == MainMenuScreen.CurScreen.CHAR_SELECT) return;
            if (clip != null) {
                clip.release();
                clip = null;
            }
            playing = false;
        }
    }

    static void invalidate() {
        if (clip != null) {
            clip.release();
            clip = null;
        }
        playing = false;
        framePosition = 0;
    }

    private static void drawBackdrop(CharacterSelectScreen screen, SpriteBatch sb) {
        if (!silentSelected(screen)) {
            playing = false;
            return;
        }
        KaguyaSkin.ensureRegistered();
        if (!KaguyaSkin.active()) {
            playing = false;
            return;
        }
        if (clip != null && clip.nsfw != KaguyaInit.nsfw) invalidate();
        if (clip == null && !failed) prepare();
        if (clip == null) return;

        if (!playing) {
            framePosition = 0;
        } else {
            framePosition = (framePosition + Math.max(0f, Gdx.graphics.getDeltaTime()) * clip.fps)
                    % clip.frameCount;
        }
        Texture frame = clip.frame((int) framePosition);
        if (frame == null) return;

        screen.bgCharImg = null;
        sb.setColor(Color.WHITE);
        float w = com.megacrit.cardcrawl.core.Settings.WIDTH;
        float h = com.megacrit.cardcrawl.core.Settings.HEIGHT;
        // Cover the entire logical game viewport, centered and without stretching.
        float scale = Math.max(w / clip.width, h / clip.height);
        float imageW = clip.width * scale, imageH = clip.height * scale;
        sb.draw(frame, (w - imageW) / 2f, (h - imageH) / 2f, imageW, imageH);
        if (!playing) System.out.println("[Kaguya] Select animation playing (" + clip.frameCount + " frames).");
        playing = true;
    }

    private static boolean silentSelected(CharacterSelectScreen screen) {
        for (CharacterOption option : screen.options) {
            if (option.selected && option.c != null && option.c.getClass() == TheSilent.class) {
                return true;
            }
        }
        return false;
    }

    private static void prepare() {
        try {
            clip = new Clip();
        } catch (Exception error) {
            failed = true;
            System.err.println("[Kaguya] Select animation unavailable: " + error);
        }
    }

    /** Asset folder next to the mod jar (works for mods/ and workshop installs). */
    static Path root() {
        try {
            Path code = Paths.get(KaguyaSelect.class.getProtectionDomain()
                    .getCodeSource().getLocation().toURI());
            Path dir = Files.isDirectory(code) ? code : code.getParent();
            return dir.resolve("KaguyaSilent_assets");
        } catch (URISyntaxException | RuntimeException error) {
            return Paths.get("mods", "KaguyaSilent_assets");
        }
    }

    private static final class Clip {
        private final boolean nsfw = KaguyaInit.nsfw;
        private final int frameCount;
        private final double fps;
        private final Path dir;
        private final int width;
        private final int height;

        int width() {
            return width;
        }
        private final byte[] buffer;
        private final byte[][] slots = new byte[4][];
        private final int[] tags = {-1, -1, -1, -1};
        private final Object lock = new Object();
        private volatile int wanted;
        private volatile boolean stop;
        private Thread worker;
        private Texture texture;
        private Pixmap pixmap;
        private int shownIndex = -1;

        private Clip() throws Exception {
            // Only normal and R18 exist for the select screen.
            dir = root().resolve(nsfw ? "select_nsfw" : "select");
            Properties manifest = new Properties();
            try (InputStream in = Files.newInputStream(dir.resolve("select.properties"))) {
                manifest.load(in);
            }
            if (Integer.parseInt(manifest.getProperty("version", "0").trim()) != 2) {
                throw new IllegalStateException("unsupported select.properties");
            }
            width = Integer.parseInt(manifest.getProperty("frameWidth", "0").trim());
            height = Integer.parseInt(manifest.getProperty("frameHeight", "0").trim());
            frameCount = Integer.parseInt(manifest.getProperty("frameCount", "0").trim());
            fps = Double.parseDouble(manifest.getProperty("fps", "0").trim());
            if (width <= 0 || height <= 0 || frameCount <= 0 || fps <= 0) {
                throw new IllegalStateException("invalid clip manifest");
            }
            buffer = new byte[width * height * 2];
            for (int i = 0; i < slots.length; i++) {
                slots[i] = new byte[buffer.length];
            }
            texture = new Texture(width, height, FORMAT);
            texture.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
            pixmap = new Pixmap(width, height, FORMAT);
            System.out.println("[Kaguya] Clip loaded: " + frameCount + " frames, " + width + "x" + height
                    + " @" + fps + "fps from " + dir);
            worker = new Thread(this::decodeLoop, "kaguya-select-decode");
            worker.setDaemon(true);
            worker.setPriority(Thread.MIN_PRIORITY);
            worker.start();
        }

        private void decodeLoop() {
            while (!stop) {
                int base = wanted;
                boolean worked = false;
                for (int offset = 0; offset < 3 && !stop; offset++) {
                    int index = Math.floorMod(base + offset, frameCount);
                    int slot = index % slots.length;
                    boolean ready;
                    synchronized (lock) {
                        ready = tags[slot] == index;
                        if (!ready) tags[slot] = -1;
                    }
                    if (ready) continue;
                    try {
                        Path file = dir.resolve(String.format(java.util.Locale.ROOT, "select-%03d.raw", index));
                        byte[] target = slots[slot];
                        java.util.zip.Inflater inflater = new java.util.zip.Inflater();
                        try (InputStream in = new InflaterInputStream(Files.newInputStream(file), inflater, 32768)) {
                            int read = 0;
                            while (read < target.length) {
                                int count = in.read(target, read, target.length - read);
                                if (count < 0) break;
                                read += count;
                            }
                            if (read != target.length) continue;
                        } finally {
                            inflater.end();
                        }
                        synchronized (lock) {
                            tags[slot] = index;
                        }
                        worked = true;
                    } catch (Exception error) {
                        // try again next round
                    }
                }
                if (!worked) {
                    try {
                        Thread.sleep(6L);
                    } catch (InterruptedException error) {
                        return;
                    }
                }
            }
        }

        private Texture frame(int index) {
            int wanted = Math.floorMod(index, frameCount);
            this.wanted = wanted;
            if (wanted == shownIndex) return texture;
            int slot = wanted % slots.length;
            ByteBuffer pixels = pixmap.getPixels();
            synchronized (lock) {
                if (tags[slot] != wanted) return shownIndex < 0 ? null : texture;
                pixels.clear();
                pixels.put(slots[slot]);
                pixels.position(0);
            }
            texture.draw(pixmap, 0, 0);
            shownIndex = wanted;
            return texture;
        }

        private void release() {
            stop = true;
            if (texture != null) {
                texture.dispose();
                texture = null;
            }
            if (pixmap != null) {
                pixmap.dispose();
                pixmap = null;
            }
        }
    }
}
