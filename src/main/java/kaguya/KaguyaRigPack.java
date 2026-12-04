package kaguya;

import com.evacipated.cardcrawl.modthespire.lib.SpirePatch;
import com.evacipated.cardcrawl.modthespire.lib.SpirePostfixPatch;
import com.evacipated.cardcrawl.mod.texturereplacer.TextureReplacer;
import com.evacipated.cardcrawl.mod.texturereplacer.TextureReplacer.TexPack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * Replaces the three Silent campfire paintings (one per act).
 *
 * <p>Rigs are not handled here: Texture Replacer only serves images, so the battle rig is installed
 * through {@code AbstractPlayer.loadAnimation} in {@link KaguyaBattleRig}.</p>
 */
@SpirePatch(clz = TextureReplacer.class, method = "initialize$texturereplacer")
public final class KaguyaRigPack {
    private static final String PACK_ID = "kaguya-silent-scenes";

    private KaguyaRigPack() {
    }

    @SpirePostfixPatch
    public static void register() {
        try {
            Path scenes = KaguyaSelect.root().resolve(KaguyaInit.nsfw ? "scenes_r18" : "scenes");
            if (!Files.isDirectory(scenes)) {
                System.out.println("[Kaguya] Campfire scenes not found under " + scenes);
                return;
            }
            TexPack pack = new TexPack(PACK_ID, "渡鸦疫医 营火");
            List<TexPack> packs = TextureReplacer.INSTANCE.getPacks$texturereplacer();
            packs.removeIf(existing -> PACK_ID.equals(existing.getId()));

            Path target = Paths.get("images", "scenes");
            int count = 0;
            for (String name : new String[]{"silent1.png", "silent2.png", "silent3.png"}) {
                Path file = scenes.resolve(name);
                if (Files.isRegularFile(file)) {
                    pack.set(target.resolve(name), file);
                    count++;
                }
            }
            packs.add(pack);
            System.out.println("[Kaguya] Campfire scenes registered: " + count
                    + " (" + (KaguyaInit.nsfw ? "R18" : "normal") + ")");
        } catch (RuntimeException error) {
            System.err.println("[Kaguya] Campfire registration failed: " + error);
        }
    }
}
