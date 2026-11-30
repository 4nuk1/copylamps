package com.example.copycatlamp;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public final class Config {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<List<? extends String>> LAMP_NAMESPACES = BUILDER
            .comment("Моды (namespace), все блоки которых со свойствами lit/powered/on/active/enabled",
                    "считаются лампами и управляются редстоуном внутри Copycat Byte.")
            .defineListAllowEmpty("lampNamespaces", List.of("more_lights"), () -> "modid", o -> o instanceof String);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> COPYCAT_TAGS = BUILDER
            .comment("Теги блоков, все блоки которых считаются copycat-ами (с материалами-лампами внутри).")
            .defineListAllowEmpty("copycatTags", List.of("create:copycat"), () -> "namespace:tag", o -> o instanceof String);

    public static final ModConfigSpec.ConfigValue<List<? extends String>> COPYCAT_NAMESPACES = BUILDER
            .comment("Моды (namespace), все блоки которых считаются copycat-ами (на случай, если они не в теге).")
            .defineListAllowEmpty("copycatNamespaces", List.of("copycats"), () -> "modid", o -> o instanceof String);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private Config() {}

    public static List<? extends String> copycatTags() {
        try { return COPYCAT_TAGS.get(); } catch (IllegalStateException e) { return List.of(); }
    }

    public static List<? extends String> copycatNamespaces() {
        try { return COPYCAT_NAMESPACES.get(); } catch (IllegalStateException e) { return List.of("copycats"); }
    }

    public static boolean isLampNamespace(String namespace) {
        try {
            return LAMP_NAMESPACES.get().contains(namespace);
        } catch (IllegalStateException e) { // конфиг ещё не загружен
            return namespace.equals("more_lights");
        }
    }
}
