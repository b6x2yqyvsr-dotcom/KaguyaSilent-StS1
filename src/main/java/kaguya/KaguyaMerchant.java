package kaguya;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.evacipated.cardcrawl.modthespire.lib.*;
import com.megacrit.cardcrawl.characters.AbstractPlayer;
import com.megacrit.cardcrawl.characters.AnimatedNpc;
import com.megacrit.cardcrawl.characters.TheSilent;
import com.megacrit.cardcrawl.dungeons.AbstractDungeon;
import com.megacrit.cardcrawl.rooms.ShopRoom;
import java.nio.file.Path;

/** The source shop clip belongs to the player. Do not touch Merchant.anim. */
public final class KaguyaMerchant {
    private static AnimatedNpc npc;
    private static String loadedFolder;
    private static String failedFolder;

    @SpirePatch(clz = ShopRoom.class, method = "dispose", paramtypez = {})
    public static class Release {
        @SpirePostfixPatch
        public static void postfix(ShopRoom room) {
            if (npc != null) {
                npc.dispose();
                npc = null;
            }
        }
    }

    @SpirePatch(clz = AbstractPlayer.class, method = "renderPlayerImage", paramtypez = {SpriteBatch.class})
    public static class PlayerImage {
        @SpirePrefixPatch
        public static SpireReturn<Void> prefix(AbstractPlayer player, SpriteBatch sb) {
            if (!(player instanceof TheSilent) || player.isDead || !KaguyaSkin.active()
                    || AbstractDungeon.player != player || AbstractDungeon.currMapNode == null
                    || !(AbstractDungeon.getCurrRoom() instanceof ShopRoom)) return SpireReturn.Continue();
            String folder = KaguyaInit.nsfw ? "merchant_r18" : "merchant";
            if (KaguyaInit.neko) folder += "_neko";
            if (folder.equals(failedFolder)) return SpireReturn.Continue();
            try {
                if (!folder.equals(loadedFolder) || npc == null) {
                    Path root = KaguyaSelect.root();
                    String stem = root.getParent().getParent().relativize(root.resolve(folder))
                            .toString().replace('\\', '/') + "/skeleton";
                    AnimatedNpc next = new AnimatedNpc(player.drawX, player.drawY,
                            stem + ".atlas", stem + ".json", "Relaxed");
                    // Scale about the same shop anchor; keep the original merchant untouched.
                    next.skeleton.getRootBone().setScale(0.70f, 0.70f);
                    if (npc != null) npc.dispose();
                    npc = next;
                    loadedFolder = folder;
                    System.out.println("[Kaguya] Shop player clip loaded: " + folder);
                }
                npc.skeleton.setPosition(player.drawX, player.drawY);
                npc.render(sb);
                return SpireReturn.Return(null);
            } catch (RuntimeException error) {
                failedFolder = folder;
                error.printStackTrace();
                return SpireReturn.Continue();
            }
        }
    }
}
