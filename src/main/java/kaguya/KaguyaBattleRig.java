package kaguya;

import com.evacipated.cardcrawl.modthespire.lib.SpirePatch;
import com.evacipated.cardcrawl.modthespire.lib.SpirePostfixPatch;
import com.evacipated.cardcrawl.modthespire.lib.SpirePrefixPatch;
import com.evacipated.cardcrawl.modthespire.lib.SpireReturn;
import com.megacrit.cardcrawl.cards.AbstractCard;
import com.megacrit.cardcrawl.characters.AbstractPlayer;
import com.megacrit.cardcrawl.characters.TheSilent;
import com.megacrit.cardcrawl.core.AbstractCreature;
import com.megacrit.cardcrawl.monsters.AbstractMonster;
import com.megacrit.cardcrawl.dungeons.AbstractDungeon;
import com.megacrit.cardcrawl.rooms.AbstractRoom;
import com.esotericsoftware.spine.AnimationState;


/**
 * Installs the ported battle rig on the Silent and drives its clips.
 *
 * <p>Sequence mirrors the original mod: the rig is swapped in, the idle clip is started explicitly,
 * and every action triggers its clip through the game's own hooks.</p>
 */
public final class KaguyaBattleRig {
    private static final String IDLE = "Idle";
    private static final String LOW_HEALTH = "LowHealth";
    private static final String ATTACK = "Attack";
    private static final String SHIV = "Shiv";
    private static final String DEATH = "Death";

    private static AbstractPlayer installed;
    private static boolean failed;
    private static AbstractRoom attackRoom;
    private static AnimationState.TrackEntry activeAttack;


    private KaguyaBattleRig() {
    }

    private static boolean ours(AbstractPlayer player) {
        return player instanceof TheSilent && !failed && KaguyaSkin.active();
    }

    private static String variantFolder() {
        if (KaguyaInit.nsfw) return KaguyaInit.neko ? "idle_r18neko" : "idle_r18";
        return KaguyaInit.neko ? "idle_neko" : "idle";
    }

    private static String relativeRig(String folder, String file) {
        java.nio.file.Path assets = KaguyaSelect.root();
        java.nio.file.Path game = assets.getParent().getParent();
        return game.relativize(assets.resolve("characters").resolve("theSilent").resolve(folder)
                .resolve(file)).toString().replace('\\', '/');
    }

    private static void install(AbstractPlayer player) {
        try {
            String folder = variantFolder();
            String atlas = relativeRig(folder, "skeleton.atlas");
            String json = relativeRig(folder, "skeleton.json");

            java.lang.reflect.Method load = null;
            for (Class<?> owner : new Class<?>[]{AbstractCreature.class, AbstractPlayer.class}) {
                try {
                    load = owner.getDeclaredMethod("loadAnimation", String.class, String.class, float.class);
                    break;
                } catch (NoSuchMethodException ignored) {
                    // try next
                }
            }
            if (load == null) {
                failed = true;
                System.err.println("[Kaguya] loadAnimation not found");
                return;
            }
            load.setAccessible(true);
            load.invoke(player, atlas, json, 1.0f);
            if (player.state == null || player.state.getData() == null) {
                failed = true;
                System.err.println("[Kaguya] Rig produced no animation state");
                return;
            }
            player.state.setAnimation(0, idleClip(player), true);

            clearAttacks();
            installed = player;
            System.out.println("[Kaguya] Battle rig installed from " + folder);
        } catch (Throwable error) {
            failed = true;
            System.err.println("[Kaguya] Battle rig install error: " + error);
        }
    }

    private static String idleClip(AbstractPlayer player) {
        try {
            if (player.currentHealth <= player.maxHealth / 2
                    && player.state.getData().getSkeletonData().findAnimation(LOW_HEALTH) != null) {
                return LOW_HEALTH;
            }
        } catch (Throwable ignored) {
            // fall through
        }
        return IDLE;
    }

    private static void clearAttacks() {
        activeAttack = null;
        attackRoom = null;
    }

    private static AbstractRoom currentRoom() {
        return AbstractDungeon.currMapNode == null ? null : AbstractDungeon.getCurrRoom();
    }

    private static void finishAttack(AbstractPlayer player) {
        if (player != installed || player.state == null || activeAttack == null) return;
        AnimationState state = player.state;
        if (player.isDead || state.getCurrent(0) != activeAttack) {
            clearAttacks();
            return;
        }
        if (attackRoom != currentRoom() || activeAttack.isComplete()) {
            clearAttacks();
            state.setAnimation(0, idleClip(player), true);
        }
    }

    @SpirePatch(clz = AbstractPlayer.class, method = "renderPlayerImage",
            paramtypez = {com.badlogic.gdx.graphics.g2d.SpriteBatch.class})
    public static class IdlePatch {
        @SpirePrefixPatch
        public static void prefix(AbstractPlayer player) {
            try {
                if (!ours(player)) return;
                if (player != installed) {
                    clearAttacks();
                    install(player);
                }
                finishAttack(player);
                if (installed == player && player.state != null && !player.isDead
                        && player.state.getCurrent(0) == null) {
                    player.state.setAnimation(0, idleClip(player), true);
                }
            } catch (Throwable error) {
                failed = true;
                System.err.println("[Kaguya] Battle rig hook failed: " + error);
            }
        }
    }

    @SpirePatch(clz = AbstractPlayer.class, method = "render",
            paramtypez = {com.badlogic.gdx.graphics.g2d.SpriteBatch.class})
    public static class EventPatch {
        @SpirePostfixPatch
        public static void postfix(AbstractPlayer player) {
            try {
                if (!ours(player)) return;
                if (player != installed) install(player);
            } catch (Throwable error) {
                failed = true;
                System.err.println("[Kaguya] Battle rig hook failed: " + error);
            }
        }
    }

    @SpirePatch(clz = AbstractPlayer.class, method = "useCard",
            paramtypez = {AbstractCard.class, AbstractMonster.class, int.class})
    public static class UseCardPatch {
        @SpirePrefixPatch
        public static void prefix(AbstractPlayer player, AbstractCard card,
                                  AbstractMonster target, int energy) {
            if (card == null || card.type != AbstractCard.CardType.ATTACK
                    || player.isDead || !ours(player)) return;
            AbstractRoom room = currentRoom();
            if (room == null || room.phase != AbstractRoom.RoomPhase.COMBAT) return;
            if (player != installed) {
                clearAttacks();
                install(player);
            }
            if (player != installed || player.state == null) return;
            String clip = SHIV.equals(card.cardID) ? SHIV : ATTACK;
            if (player.state.getData().getSkeletonData().findAnimation(clip) == null) return;
            if (attackRoom != room) clearAttacks();
            attackRoom = room;
            // A new attack replaces the current one, even if both use the same clip.
            activeAttack = player.state.setAnimation(0, clip, false);
        }
    }

    @SpirePatch(clz = AbstractPlayer.class, method = "playDeathAnimation", paramtypez = {})
    public static class DeathPatch {
        @SpirePrefixPatch
        public static SpireReturn<Void> prefix(AbstractPlayer player) {
            try {
                if (!ours(player) || installed != player || player.state == null
                        || player.state.getData().getSkeletonData().findAnimation(DEATH) == null)
                    return SpireReturn.Continue();
                clearAttacks();
                com.esotericsoftware.spine.AnimationState.TrackEntry current = player.state.getCurrent(0);
                if (current != null && DEATH.equals(current.getAnimation().getName())) return SpireReturn.Return(null);
                com.esotericsoftware.spine.AnimationState.TrackEntry entry =
                        player.state.setAnimation(0, DEATH, false);
                if (entry != null) entry.setTimeScale(0.75f);
                System.out.println("[Kaguya] Death clip started (hook)");
                java.lang.reflect.Field field = AbstractCreature.class.getDeclaredField("skeleton");
                field.setAccessible(true);
                Object value = field.get(player);
                if (value instanceof com.esotericsoftware.spine.Skeleton) {
                    com.esotericsoftware.spine.Skeleton skeleton = (com.esotericsoftware.spine.Skeleton) value;
                    player.state.apply(skeleton);
                    skeleton.updateWorldTransform();
                }
                return SpireReturn.Return(null);
            } catch (Throwable error) {
                System.err.println("[Kaguya] Death hook failed: " + error);
                return SpireReturn.Continue();
            }
        }
    }
}
