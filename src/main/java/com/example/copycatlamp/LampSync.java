package com.example.copycatlamp;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.util.HashMap;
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
    /** Блок, на который реагируем. Чтобы поддержать другие блоки Copycats+, добавьте их id сюда. */
    private static final ResourceLocation BYTE_ID =
            ResourceLocation.fromNamespaceAndPath("copycats", "copycat_byte");

    private static final Map<ResourceKey<Level>, LongSet> PENDING_BLOCKS = new HashMap<>();
    private static final Map<ResourceKey<Level>, LongSet> PENDING_CHUNKS = new HashMap<>();
    private static final Map<String, Boolean> LAMP_CACHE = new HashMap<>();

    private static Block byteBlock;
    private static boolean byteResolved;

    private LampSync() {}

    private static Block byteBlock() {
        if (!byteResolved) {
            Optional<Block> b = BuiltInRegistries.BLOCK.getOptional(BYTE_ID);
            byteBlock = b.orElse(null);
            byteResolved = true;
        }
        return byteBlock;
    }

    public static void clear() {
        PENDING_BLOCKS.clear();
        PENDING_CHUNKS.clear();
    }

    // ---------------------------------------------------------------- события

    public static void onNeighborNotify(BlockEvent.NeighborNotifyEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Block byteBlock = byteBlock();
        if (byteBlock == null) return;

        BlockPos pos = event.getPos();
        for (Direction dir : event.getNotifiedSides()) {
            BlockPos n = pos.relative(dir);
            if (level.hasChunkAt(n) && level.getBlockState(n).is(byteBlock)) {
                PENDING_BLOCKS.computeIfAbsent(level.dimension(), k -> new LongOpenHashSet()).add(n.asLong());
            }
        }
    }

    public static void onRightClick(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Block byteBlock = byteBlock();
        if (byteBlock == null) return;

        BlockPos pos = event.getPos();
        if (level.getBlockState(pos).is(byteBlock)) {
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

        Block byteBlock = byteBlock();
        if (byteBlock == null) {
            if (blocks != null) blocks.clear();
            if (chunks != null) chunks.clear();
            return;
        }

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
                    if (chunk.getBlockState(p).is(byteBlock)) work.add(p.asLong());
                }
            }
        }

        for (long l : work) {
            BlockPos pos = BlockPos.of(l);
            if (!level.hasChunkAt(pos)) continue;
            BlockState state = level.getBlockState(pos);
            if (!state.is(byteBlock)) continue;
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

    /** Рекурсивно ищет состояния блоков (Name/Properties) редстоун-ламп и выставляет lit. */
    private static boolean applyLit(Tag tag, boolean lit) {
        boolean changed = false;
        if (tag instanceof CompoundTag c) {
            if (c.contains("Name", Tag.TAG_STRING) && isLamp(c.getString("Name"))) {
                CompoundTag props = c.contains("Properties", Tag.TAG_COMPOUND)
                        ? c.getCompound("Properties") : new CompoundTag();
                String want = Boolean.toString(lit);
                if (!want.equals(props.getString("lit"))) {
                    props.putString("lit", want);
                    c.put("Properties", props);
                    changed = true;
                }
            }
            for (String key : c.getAllKeys().toArray(new String[0])) {
                Tag child = c.get(key);
                if (child != null) changed |= applyLit(child, lit);
            }
        } else if (tag instanceof ListTag list) {
            for (Tag child : list) changed |= applyLit(child, lit);
        }
        return changed;
    }

    private static boolean isLamp(String name) {
        return LAMP_CACHE.computeIfAbsent(name, n -> {
            ResourceLocation id = ResourceLocation.tryParse(n);
            if (id == null) return false;
            return BuiltInRegistries.BLOCK.getOptional(id).filter(b -> b instanceof RedstoneLampBlock).isPresent();
        });
    }
}
