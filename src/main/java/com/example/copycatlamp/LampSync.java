package com.example.copycatlamp;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CopperBulbBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Синхронизирует состояние lit у материала "redstone lamp", наложенного на Copycat Byte,
 * с редстоун-сигналом, приходящим в блок.
 *
 * Работа с Copycats+ идёт без compile-зависимости: блок-сущность сохраняется в NBT,
 * во всех вложенных состояниях блока (Name/Properties) для ламп выставляется lit,
 * после чего NBT загружается обратно и клиентам отправляется обновление.
 */
public final class LampSync {
    private static final Map<ResourceKey<Level>, LongSet> PENDING_BLOCKS = new HashMap<>();
    private static final Map<ResourceKey<Level>, LongSet> PENDING_CHUNKS = new HashMap<>();
    private static final Map<String, LampInfo> LAMP_CACHE = new HashMap<>();
    private static final LampInfo NOT_A_LAMP = new LampInfo(Mode.NONE, List.of());

    /** Булевы свойства, которыми обычно управляют лампы. */
    private static final String[] DRIVEN = {"lit", "powered", "on", "active", "enabled"};
    private static final String[] KEYWORDS = {"lamp", "light", "lantern", "bulb", "led", "lumin", "glow"};

    private record LampInfo(Mode mode, List<String> props) {}

    /** Блоки из модов, которые не определились автоматически, можно добавить в этот тег. */
    private static final TagKey<Block> LAMP_TAG =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(CopycatLamp.MOD_ID, "redstone_lamps"));

    /** NONE — не лампа; DIRECT — lit = есть сигнал; BULB — как медная лампочка (переключается по фронту). */
    private enum Mode { NONE, DIRECT, BULB }

    private static final Map<Block, Boolean> COPYCAT_CACHE = new IdentityHashMap<>();
    private static final TagKey<Block> CREATE_COPYCAT_TAG =
            TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("create", "copycat"));

    private LampSync() {}

    /** Блок — copycat, если он в теге create:copycat, в тегах/модах из конфига. */
    private static boolean isCopycat(BlockState state) {
        Block block = state.getBlock();
        Boolean cached = COPYCAT_CACHE.get(block);
        if (cached != null) return cached;
        boolean result = state.is(CREATE_COPYCAT_TAG);
        if (!result) {
            for (String t : Config.copycatTags()) {
                ResourceLocation rl = ResourceLocation.tryParse(t);
                if (rl != null && state.is(TagKey.create(Registries.BLOCK, rl))) { result = true; break; }
            }
        }
        if (!result) {
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
            result = Config.copycatNamespaces().contains(id.getNamespace());
        }
        COPYCAT_CACHE.put(block, result);
        return result;
    }

    public static void clearLampCache() {
        LAMP_CACHE.clear();
        COPYCAT_CACHE.clear();
    }

    public static void clear() {
        PENDING_BLOCKS.clear();
        PENDING_CHUNKS.clear();
    }

    // ---------------------------------------------------------------- события

    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        for (Direction dir : event.getNotifiedSides()) {
            BlockPos n = pos.relative(dir);
            if (level.hasChunkAt(n) && isCopycat(level.getBlockState(n))) {
                PENDING_BLOCKS.computeIfAbsent(level.dimension(), k -> new LongOpenHashSet()).add(n.asLong());
            }
        }
    }

    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos pos = event.getPos();
        if (isCopycat(level.getBlockState(pos))) {
            // Игрок мог наложить лампу (или поставить ещё один байт) — проверим состояние в конце тика.
            PENDING_BLOCKS.computeIfAbsent(level.dimension(), k -> new LongOpenHashSet()).add(pos.asLong());
        }
    }

    public static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        ChunkPos cp = event.getChunk().getPos();
        PENDING_CHUNKS.computeIfAbsent(level.dimension(), k -> new LongOpenHashSet()).add(ChunkPos.asLong(cp.x, cp.z));
    }

    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;

        LongSet blocks = PENDING_BLOCKS.get(level.dimension());
        LongSet chunks = PENDING_CHUNKS.get(level.dimension());
        boolean noBlocks = blocks == null || blocks.isEmpty();
        boolean noChunks = chunks == null || chunks.isEmpty();
        if (noBlocks && noChunks) return;

        LongSet work = new LongOpenHashSet();
        if (!noBlocks) {
            work.addAll(blocks);
            blocks.clear();
        }
        if (!noChunks) {
            LongSet chunkWork = new LongOpenHashSet(chunks);
            chunks.clear();
            for (long c : chunkWork) {
                ChunkPos cp = new ChunkPos(c);
                LevelChunk chunk = level.getChunkSource().getChunkNow(cp.x, cp.z);
                if (chunk == null) continue;
                for (BlockPos p : chunk.getBlockEntitiesPos()) {
                    if (isCopycat(chunk.getBlockState(p))) work.add(p.asLong());
                }
            }
        }

        for (long l : work) {
            BlockPos pos = BlockPos.of(l);
            if (!level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (!isCopycat(state)) continue;
            BlockEntity be = level.getBlockEntity(pos);
            if (be == null) continue;
            sync(level, pos, state, be, level.hasNeighborSignal(pos));
        }
    }

    // ------------------------------------------------------------- синхронизация

    private static void sync(ServerLevel level, BlockPos pos, BlockState state, BlockEntity be, boolean lit) {
        CompoundTag tag = be.saveWithoutMetadata(level.registryAccess());
        if (!applyLit(tag, lit)) return; // ламп нет или состояние уже верное

        be.loadWithComponents(tag, level.registryAccess());
        be.setChanged();
        level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        level.getLightEngine().checkBlock(pos);
    }

    /** Рекурсивно ищет состояния блоков (Name/Properties) ламп и подгоняет их под сигнал. */
    private static boolean applyLit(Tag tag, boolean powered) {
        boolean changed = false;
        if (tag instanceof CompoundTag c) {
            if (c.contains("Name", Tag.TAG_STRING)) {
                LampInfo info = infoOf(c.getString("Name"));
                if (info.mode() != Mode.NONE) changed |= applyToState(c, info, powered);
            }
            for (String key : c.getAllKeys().toArray(new String[0])) {
                Tag child = c.get(key);
                if (child != null) changed |= applyLit(child, powered);
            }
        } else if (tag instanceof ListTag list) {
            for (Tag child : list) changed |= applyLit(child, powered);
        }
        return changed;
    }

    private static boolean applyToState(CompoundTag state, LampInfo info, boolean powered) {
        CompoundTag props = state.contains("Properties", Tag.TAG_COMPOUND)
                ? state.getCompound("Properties") : new CompoundTag();
        boolean changed = false;
        if (info.mode() == Mode.DIRECT) {
            String want = Boolean.toString(powered);
            for (String name : info.props()) {
                if (!want.equals(props.getString(name))) {
                    props.putString(name, want);
                    changed = true;
                }
            }
        } else { // BULB: powered следует за сигналом, lit переключается при появлении сигнала
            boolean wasPowered = "true".equals(props.getString("powered"));
            if (wasPowered != powered) {
                props.putString("powered", Boolean.toString(powered));
                if (powered) {
                    boolean wasLit = "true".equals(props.getString("lit"));
                    props.putString("lit", Boolean.toString(!wasLit));
                }
                changed = true;
            }
        }
        if (changed) state.put("Properties", props);
        return changed;
    }

    private static List<String> drivenProps(BlockState def) {
        List<String> out = new ArrayList<>();
        for (String n : DRIVEN) {
            for (Property<?> p : def.getProperties()) {
                if (p instanceof BooleanProperty && p.getName().equals(n)) {
                    out.add(n);
                    break;
                }
            }
        }
        return out;
    }

    private static LampInfo infoOf(String name) {
        return LAMP_CACHE.computeIfAbsent(name, n -> {
            ResourceLocation id = ResourceLocation.tryParse(n);
            if (id == null) return NOT_A_LAMP;
            Optional<Block> opt = BuiltInRegistries.BLOCK.getOptional(id);
            if (opt.isEmpty()) return NOT_A_LAMP;
            Block block = opt.get();
            BlockState def = block.defaultBlockState();

            if (block instanceof CopperBulbBlock) return new LampInfo(Mode.BULB, List.of());
            if (block instanceof RedstoneLampBlock) return new LampInfo(Mode.DIRECT, List.of("lit"));

            List<String> props = drivenProps(def);
            if (props.isEmpty()) return NOT_A_LAMP;

            // 1) явно добавленные блоки (тег)
            if (block.builtInRegistryHolder().is(LAMP_TAG)) return new LampInfo(Mode.DIRECT, props);
            // 2) целые моды из конфига (по умолчанию more_lights)
            if (Config.isLampNamespace(id.getNamespace())) return new LampInfo(Mode.DIRECT, props);
            // 3) эвристика для остальных модов: id похож на лампу/светильник
            if (!id.getNamespace().equals("minecraft")) {
                String path = id.getPath().toLowerCase(Locale.ROOT);
                for (String k : KEYWORDS) {
                    if (path.contains(k)) return new LampInfo(Mode.DIRECT, props);
                }
            }
            return NOT_A_LAMP;
        });
    }
}
