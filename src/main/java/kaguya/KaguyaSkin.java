package kaguya;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.ArrayList;

/**
 * Optional integration with the Feminization skin switcher.
 *
 * <p>Everything here is reflective: the mod must keep working when that mod is not installed.
 * The backdrop is only drawn while this entry is the selected one, so other skins stay visible.</p>
 */
final class KaguyaSkin {
    private static final String UTIL = "feminization.utils.FeminizationUtil";
    private static final String INFO = "feminization.utils.CharacterSelectionInfo";

    private static boolean bound;
    private static boolean available;
    private static Class<?> utilClass;
    private static Class<?> infoClass;
    private static Object entry;
    private static boolean oursSelected;

    private KaguyaSkin() {
    }

    static void bind() {
        if (bound) return;
        bound = true;
        try {
            utilClass = Class.forName(UTIL);
            infoClass = Class.forName(INFO);
            available = true;
            System.out.println("[Kaguya] Skin switcher detected.");
        } catch (ClassNotFoundException error) {
            available = false;
            System.out.println("[Kaguya] Skin switcher absent; backdrop runs standalone.");
        }
    }

    private static Field listField() throws NoSuchFieldException {
        return utilClass.getField("silentSelections");
    }

    private static ArrayList<Object> list() {
        try {
            Object value = listField().get(null);
            return value instanceof ArrayList ? (ArrayList<Object>) value : null;
        } catch (ReflectiveOperationException | RuntimeException error) {
            return null;
        }
    }

    private static Object newEntry() {
        try {
            Constructor<?> constructor = infoClass.getConstructor();
            Object info = constructor.newInstance();
            infoClass.getField("id").set(info, "kaguya");
            infoClass.getField("name").set(info, "渡鸦疫医");
            return info;
        } catch (ReflectiveOperationException | RuntimeException error) {
            System.err.println("[Kaguya] Cannot build skin entry: " + error);
            return null;
        }
    }

    /** Adds the entry once the companion mod has built its list. */
    static void ensureRegistered() {
        bind();
        if (!available) return;
        ArrayList<Object> current = list();
        if (current == null || current.isEmpty()) return;
        if (entry != null && current.contains(entry)) return;
        if (entry == null) entry = newEntry();
        if (entry == null) return;
        current.add(entry);
        System.out.println("[Kaguya] Skin entry registered at index " + (current.size() - 1));
    }

    /** True when this mod's entry is the active one, or when the switcher is unavailable. */
    static boolean active() {
        bind();
        if (!available) return true;
        ensureRegistered();
        if (entry == null) return true;
        ArrayList<Object> current = list();
        if (current == null) return true;
        int index = current.indexOf(entry);
        if (index < 0) return true;
        try {
            int selected = utilClass.getField("silentSelected").getInt(null);
            if (selected < 0 || selected >= current.size()) return true;
            oursSelected = current.get(selected) == entry;
            return oursSelected;
        } catch (ReflectiveOperationException | RuntimeException error) {
            return true;
        }
    }
}
