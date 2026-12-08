package com.example.stickmen;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

public class PortalEntity extends Entity {
    private UUID owner;
    private int spawned;

    public PortalEntity(EntityType<? extends PortalEntity> type, Level level) {
        super(type, level);
    }

    public static void open(ServerPlayer player) {
        ServerLevel level = player.level();
        PortalEntity portal = StickmenMod.PORTAL.get().create(level, EntitySpawnReason.EVENT);
        if (portal == null) return;
        Vec3 forward = Vec3.directionFromRotation(0, player.getYRot());
        Vec3 pos = player.position().add(forward.scale(3));
        portal.snapTo(pos.x, pos.y, pos.z, player.getYRot() + 180, 0);
        portal.owner = player.getUUID();
        level.addFreshEntity(portal);
        portal.playSound(Ids.sound("block.portal.trigger"), 0.4F, 1.6F);
    }

    @Override
    public void tick() {
        super.tick();
        if (level().isClientSide()) {
            level().addParticle(ParticleTypes.END_ROD, getRandomX(0.8), getRandomY(), getRandomZ(0.8), 0, 0.01, 0);
            return;
        }
        // Стикмены выходят по одному раз в 1.5 секунды
        if (tickCount >= 40 && tickCount % 30 == 10 && spawned < StickmanEntity.NAMES.length) {
            var player = owner == null ? null : level().getPlayerByUUID(owner);
            var stickman = StickmenMod.STICKMAN.get().create(level(), EntitySpawnReason.EVENT);
            if (player != null && stickman != null) {
                stickman.snapTo(getX(), getY(), getZ(), getYRot(), 0);
                stickman.setup(player, spawned);
                Vec3 out = Vec3.directionFromRotation(0, getYRot()).scale(0.3);
                stickman.setDeltaMovement(out.x, 0.2, out.z);
                level().addFreshEntity(stickman);
                level().playSound(null, blockPosition(), Ids.sound("entity.enderman.teleport"),
                        SoundSource.NEUTRAL, 0.5F, 1.5F);
                spawned++;
            }
        }
        if (tickCount > 220) discard();
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        return false;
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {}
    @Override protected void readAdditionalSaveData(ValueInput input) {}
    @Override protected void addAdditionalSaveData(ValueOutput output) {}
}
