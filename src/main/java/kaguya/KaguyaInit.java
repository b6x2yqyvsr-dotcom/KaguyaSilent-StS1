package kaguya;

import basemod.BaseMod;
import basemod.ModLabeledToggleButton;
import basemod.ModPanel;
import basemod.interfaces.PostInitializeSubscriber;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.evacipated.cardcrawl.modthespire.lib.SpireConfig;
import com.evacipated.cardcrawl.modthespire.lib.SpireInitializer;
import com.megacrit.cardcrawl.helpers.FontHelper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Registers the badge and the two switches shown in the ModTheSpire mod list.
 *
 * <p>The panel is built in {@code receivePostInitialize}: at {@code @SpireInitializer} time the game
 * fonts are still null, and constructing a labelled toggle there throws a NullPointerException.</p>
 */
@SpireInitializer
public class KaguyaInit implements PostInitializeSubscriber {
    private static SpireConfig config;

    /** Use the alternate (R18) artwork set. */
    public static boolean nsfw = false;
    /** Use the cat-ear (neko) artwork set; ignored where that variant does not exist. */
    public static boolean neko = false;

    private KaguyaInit() {
    }

    public static void initialize() {
        loadConfig();
        BaseMod.subscribe(new KaguyaInit());
    }

    @Override
    public void receivePostInitialize() {
        registerBadge();
    }

    private static void loadConfig() {
        Properties defaults = new Properties();
        defaults.setProperty("nsfw", "false");
        defaults.setProperty("neko", "false");
        try {
            config = new SpireConfig("kaguya_silent", "kaguya_silent", defaults);
            nsfw = config.getBool("nsfw");
            neko = config.getBool("neko");
        } catch (Exception error) {
            System.err.println("[Kaguya] Config unavailable, using defaults: " + error);
        }
        System.out.println("[Kaguya] Config: nsfw=" + nsfw + " neko=" + neko);
    }

    private static void registerBadge() {
        try {
            ModPanel panel = new ModPanel();
            float y = 500f;

            ModLabeledToggleButton nsfwButton = new ModLabeledToggleButton(
                    "允许R18内容（差分立绘）", 350f, y, Color.WHITE, FontHelper.buttonLabelFont,
                    nsfw, panel, label -> {
                    }, toggle -> {
                        nsfw = toggle.enabled;
                        save();
                        KaguyaSelect.invalidate();
                    });
            panel.addUIElement(nsfwButton);
            y -= 60f;

            ModLabeledToggleButton nekoButton = new ModLabeledToggleButton(
                    "使用猫耳差分（neko）", 350f, y, Color.WHITE, FontHelper.buttonLabelFont,
                    neko, panel, label -> {
                    }, toggle -> {
                        neko = toggle.enabled;
                        save();
                        KaguyaSelect.invalidate();
                    });
            panel.addUIElement(nekoButton);

            Texture badge = null;
            try {
                Path file = KaguyaSelect.root().resolve("badge.png");
                if (Files.isRegularFile(file)) {
                    badge = new Texture(Gdx.files.absolute(file.toString()));
                }
            } catch (RuntimeException error) {
                System.err.println("[Kaguya] Badge image missing: " + error);
            }
            BaseMod.registerModBadge(badge, "渡鸦疫医 Kaguya Silent", "Shirayoi=Kaguya",
                    "渡鸦疫医的塔1移植版：选人界面动画 + 差分开关。", panel);
            System.out.println("[Kaguya] Mod badge registered.");
        } catch (Throwable error) {
            System.err.println("[Kaguya] Mod badge failed: " + error);
        }
    }

    private static void save() {
        if (config == null) return;
        try {
            config.setBool("nsfw", nsfw);
            config.setBool("neko", neko);
            config.save();
        } catch (Exception error) {
            System.err.println("[Kaguya] Cannot save config: " + error);
        }
    }
}
