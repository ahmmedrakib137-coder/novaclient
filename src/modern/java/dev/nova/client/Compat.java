package dev.nova.client;

import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.SkinTextures;
import net.minecraft.util.Identifier;

import java.lang.reflect.*;

/**
 * Parts of the Minecraft API that differ between versions (this copy: 1.21.9+).
 * 1.21.9 turned key categories and skin textures into new record types, so they are built with reflection.
 */
public final class Compat {
    public static KeyBinding newKey(String name, int key) {
        try {
            Identifier id = Identifier.of("novaclient", "main");
            Class<?> cat = KeyBinding.Category.class;
            Object category = null;
            for (Method m : cat.getMethods()) {
                if (Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 1
                        && m.getParameterTypes()[0] == Identifier.class && m.getReturnType() == cat) {
                    category = m.invoke(null, id);
                    break;
                }
            }
            if (category == null) category = cat.getConstructor(Identifier.class).newInstance(id);
            return new KeyBinding(name, InputUtil.Type.KEYSYM, key, (KeyBinding.Category) category);
        } catch (Exception e) {
            throw new RuntimeException("Nova Client: key category failed", e);
        }
    }

    /** Keeps cape/elytra/model of the original skin and swaps only the body texture. */
    public static SkinTextures skin(SkinTextures o, Identifier id, boolean slim) {
        try {
            RecordComponent[] rc = SkinTextures.class.getRecordComponents();
            Object[] args = new Object[rc.length];
            Class<?>[] types = new Class<?>[rc.length];
            for (int i = 0; i < rc.length; i++) {
                types[i] = rc[i].getType();
                args[i] = rc[i].getAccessor().invoke(o);
            }
            args[0] = texture(types[0], id);
            Constructor<?> c = SkinTextures.class.getDeclaredConstructor(types);
            c.setAccessible(true);
            return (SkinTextures) c.newInstance(args);
        } catch (Exception e) {
            return null; // fall back to the normal skin instead of crashing
        }
    }

    private static Object texture(Class<?> type, Identifier id) throws Exception {
        if (type == Identifier.class) return id;
        for (Class<?> impl : type.getDeclaringClass().getDeclaredClasses()) {
            if (impl.isInterface() || !type.isAssignableFrom(impl)) continue;
            for (Constructor<?> k : impl.getDeclaredConstructors()) {
                Class<?>[] p = k.getParameterTypes();
                if (p.length == 2 && p[0] == Identifier.class && p[1] == Identifier.class) {
                    k.setAccessible(true);
                    return k.newInstance(id, id);
                }
            }
        }
        throw new IllegalStateException("unknown skin texture type");
    }

    /** Hitbox rendering moved in 1.21.9 (debug rework): not supported on these versions. */
    public static void setHitboxes(boolean on) { }
}
