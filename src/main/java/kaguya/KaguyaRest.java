package kaguya;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.evacipated.cardcrawl.modthespire.lib.SpirePatch;
import com.evacipated.cardcrawl.modthespire.lib.SpirePostfixPatch;
import com.megacrit.cardcrawl.characters.AnimatedNpc;
import com.megacrit.cardcrawl.core.Settings;
import com.megacrit.cardcrawl.rooms.RestRoom;

/**
 * Draws the character beside the campfire.
 *
 * <p>The vanilla rest screen renders only the fire: the {@code images/scenes/silentN.png} paintings
 * belong to the intro {@code Cutscene}, not this room. So the rig is drawn explicitly here.</p>
 */
public final class KaguyaRest {
    private static AnimatedNpc npc;
    private static boolean failed;
    private static int loadedAct;
    private static boolean loadedNsfw;

    private KaguyaRest() {
    }

    @SpirePatch(clz = com.megacrit.cardcrawl.characters.AbstractPlayer.class, method = "renderShoulderImg",
            paramtypez = {SpriteBatch.class})
    public static class RenderPatch {
        @com.evacipated.cardcrawl.modthespire.lib.SpirePrefixPatch
        public static com.evacipated.cardcrawl.modthespire.lib.SpireReturn<Void> prefix(
                com.megacrit.cardcrawl.characters.AbstractPlayer player, SpriteBatch sb) {
            try {
                if (failed || !(player instanceof com.megacrit.cardcrawl.characters.TheSilent)
                        || com.megacrit.cardcrawl.dungeons.AbstractDungeon.player != player
                        || com.megacrit.cardcrawl.dungeons.AbstractDungeon.currMapNode == null
                        || !(com.megacrit.cardcrawl.dungeons.AbstractDungeon.getCurrRoom() instanceof RestRoom)
                        || !KaguyaSkin.active()) return com.evacipated.cardcrawl.modthespire.lib.SpireReturn.Continue();
                int act = com.megacrit.cardcrawl.dungeons.AbstractDungeon.actNum;
                if (npc != null && (loadedAct != act || loadedNsfw != KaguyaInit.nsfw)) release();
                if (npc == null && !create()) return com.evacipated.cardcrawl.modthespire.lib.SpireReturn.Continue();
                npc.render(sb);
                return com.evacipated.cardcrawl.modthespire.lib.SpireReturn.Return(null);
            } catch (Throwable error) {
                failed = true;
                System.err.println("[Kaguya] Campfire character failed: " + error);
                return com.evacipated.cardcrawl.modthespire.lib.SpireReturn.Continue();
            }
        }
    }

    static void release() {
        if (npc != null) {
            npc.dispose();
            npc = null;
        }
    }

    @SpirePatch(clz = com.megacrit.cardcrawl.dungeons.AbstractDungeon.class,
            method = "render", paramtypez = {SpriteBatch.class})
    public static class ReleasePatch {
        @com.evacipated.cardcrawl.modthespire.lib.SpirePrefixPatch
        public static void prefix() {
            if (npc != null && (com.megacrit.cardcrawl.dungeons.AbstractDungeon.currMapNode == null
                    || !(com.megacrit.cardcrawl.dungeons.AbstractDungeon.getCurrRoom() instanceof RestRoom))) release();
        }
    }

    private static boolean create() {
        try {
            int act = com.megacrit.cardcrawl.dungeons.AbstractDungeon.actNum;
            int visualAct = Math.max(1, Math.min(3, act));
            String folder = (KaguyaInit.nsfw ? "rest_r18" : "rest") + "/act" + visualAct;
            java.nio.file.Path assets = KaguyaSelect.root();
            java.nio.file.Path game = assets.getParent().getParent();
            String atlas = game.relativize(assets.resolve(folder).resolve("skeleton.atlas"))
                    .toString().replace('\\', '/');
            String json = atlas.replace("skeleton.atlas", "skeleton.json");
            String clip = visualAct == 2 ? "Act2" : (visualAct == 3 ? "Act3" : "Idle");
            npc = new AnimatedNpc(Settings.WIDTH * 0.28f, Settings.HEIGHT * 0.10f, atlas, json, clip);
            loadedAct = act;
            loadedNsfw = KaguyaInit.nsfw;
            System.out.println("[Kaguya] Campfire character created from " + folder + " (" + clip + ")");
            return true;
        } catch (Throwable error) {
            failed = true;
            System.err.println("[Kaguya] Campfire character error: " + error);
            return false;
        }
    }
}
