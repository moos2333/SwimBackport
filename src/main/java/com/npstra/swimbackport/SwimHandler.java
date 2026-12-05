package com.npstra.swimbackport;

import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraftforge.fml.common.ObfuscationReflectionHelper;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

public class SwimHandler {
    private static final float SWIM_WIDTH = 0.6F;
    private static final float SWIM_HEIGHT = 0.6F;
    private static final float NORMAL_WIDTH = 0.6F;
    private static final float NORMAL_HEIGHT = 1.8F;
    private static final float SNEAK_HEIGHT = 1.65F;
    private static final float SWIM_EYE_HEIGHT = 0.4F;
    private static final float NORMAL_EYE_HEIGHT = 1.62F;
    private static final float SWIM_SPEED = 0.28F;
    private static final float VERTICAL_SPEED = 0.04F;

    private static class SwimState {
        boolean swimming;
        boolean hadNoGravity;
        float forward;
        float strafe;
        boolean jumping;
        boolean sneaking;
    }

    private final Map<EntityPlayer, SwimState> states = Collections.synchronizedMap(new WeakHashMap<EntityPlayer, SwimState>());
    private final Field isJumpingField;
    private final boolean hasJumpingReflection;

    public SwimHandler() {
        Field field = null;
        try {
            field = ObfuscationReflectionHelper.findField(EntityLivingBase.class, "isJumping");
            field.setAccessible(true);
        } catch (Exception e) {
            field = null;
        }
        this.isJumpingField = field;
        this.hasJumpingReflection = field != null;
    }

    @SubscribeEvent
    public void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        resetPlayer(event.player);
    }

    @SubscribeEvent
    public void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        resetPlayer(event.player);
    }

    private void resetPlayer(EntityPlayer player) {
        SwimState state = states.remove(player);
        if (state != null && state.swimming) {
            player.setNoGravity(state.hadNoGravity);
        }
        applyNormalSize(player);
        player.eyeHeight = NORMAL_EYE_HEIGHT;
        player.setSprinting(false);
        resetMotionAndGround(player);
    }

    @SubscribeEvent
    public void onPlayerTickStart(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        EntityPlayer player = event.player;
        boolean eyesInWater = player.isInsideOfMaterial(Material.WATER);
        boolean bodyInWater = player.isInWater() && isWaterAtFeet(player);

        SwimState state;
        synchronized (states) {
            state = states.get(player);
            if (state == null) {
                state = new SwimState();
                states.put(player, state);
            }
        }

        if (state.swimming && (!eyesInWater || !bodyInWater || !player.isSprinting())) {
            exitSwimming(player, state);
            return;
        }

        boolean shouldSwim = eyesInWater && player.isSprinting() && !player.isOnLadder() && !player.noClip
                && player.isEntityAlive() && !player.isPlayerSleeping();
        if (shouldSwim != state.swimming) {
            if (shouldSwim) {
                enterSwimming(player, state);
            } else {
                exitSwimming(player, state);
            }
            state.swimming = shouldSwim;
        }

        if (shouldSwim) {
            state.forward = player.moveForward;
            state.strafe = player.moveStrafing;
            state.jumping = false;
            if (hasJumpingReflection) {
                try {
                    state.jumping = isJumpingField.getBoolean(player);
                } catch (Exception ignored) {
                    state.jumping = false;
                }
            }
            state.sneaking = player.isSneaking();

            player.moveForward = 0.0F;
            player.moveStrafing = 0.0F;
            player.setNoGravity(true);
        }
    }

    @SubscribeEvent
    public void onPlayerTickEnd(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        EntityPlayer player = event.player;
        SwimState state = states.get(player);
        if (state == null || !state.swimming) return;
        if (!player.isEntityAlive() || player.isPlayerSleeping() || !player.isSprinting()
                || !player.isInsideOfMaterial(Material.WATER) || !player.isInWater() || !isWaterAtFeet(player)) {
            exitSwimming(player, state);
            return;
        }
        applySwimmingSize(player);
        player.eyeHeight = SWIM_EYE_HEIGHT;
        applySwimMovement(player, state);
    }

    private void enterSwimming(EntityPlayer player, SwimState state) {
        state.hadNoGravity = player.hasNoGravity();
        applySwimmingSize(player);
        player.setNoGravity(true);
        player.setSprinting(true);
    }

    private void exitSwimming(EntityPlayer player, SwimState state) {
        if (!canExitSwimming(player)) {
            ensureSafePosition(player);
        }
        if (canExitSwimming(player)) {
            applyNormalSize(player);
        }
        player.eyeHeight = NORMAL_EYE_HEIGHT;
        player.setNoGravity(state.hadNoGravity);
        player.setSprinting(false);
        resetMotionAndGround(player);
        state.swimming = false;
        state.forward = 0.0F;
        state.strafe = 0.0F;
        state.jumping = false;
        state.sneaking = false;
    }

    private void applySwimMovement(EntityPlayer player, SwimState state) {
        float forward = state.forward;
        float strafe = state.strafe;
        boolean jumping = state.jumping;
        boolean sneaking = state.sneaking;

        if (forward == 0.0F && strafe == 0.0F && !sneaking && !jumping) {
            player.motionX *= 0.9D;
            player.motionZ *= 0.9D;
            player.motionY = Math.max(player.motionY - 0.005D, -0.5D);
            player.move(MoverType.SELF, player.motionX, player.motionY, player.motionZ);
            player.motionX = 0.0D;
            player.motionY = 0.0D;
            player.motionZ = 0.0D;
            player.fallDistance = 0.0F;
            return;
        }

        IAttributeInstance swimSpeedAttr = player.getAttributeMap().getAttributeInstanceByName("forge.swimSpeed");
        float swimSpeedMultiplier = swimSpeedAttr != null ? (float) swimSpeedAttr.getAttributeValue() : 1.0F;
        int depthStrider = EnchantmentHelper.getMaxEnchantmentLevel(Enchantments.DEPTH_STRIDER, player);
        float depthStriderBonus = 1.0F + depthStrider * 0.333F;
        float finalSpeed = SWIM_SPEED * depthStriderBonus * swimSpeedMultiplier;

        float yawRad = player.rotationYaw * 0.017453292F;
        float pitchRad = player.rotationPitch * 0.017453292F;
        float lookF = MathHelper.cos(-yawRad - (float) Math.PI);
        float lookF1 = MathHelper.sin(-yawRad - (float) Math.PI);
        float lookF2 = -MathHelper.cos(-pitchRad);
        float lookF3 = MathHelper.sin(-pitchRad);
        float cosYaw = MathHelper.cos(yawRad);
        float sinYaw = MathHelper.sin(yawRad);
        double forwardScale = forward * finalSpeed;
        double strafeScale = strafe * finalSpeed;

        double motionX = (double) (lookF1 * lookF2) * forwardScale + (double) cosYaw * strafeScale;
        double motionY = (double) lookF3 * forwardScale;
        double motionZ = (double) (lookF * lookF2) * forwardScale + (double) sinYaw * strafeScale;

        if (sneaking) {
            motionY -= VERTICAL_SPEED;
        } else if (jumping) {
            motionY += VERTICAL_SPEED;
        } else {
            motionY -= 0.005D;
        }

        player.motionX = motionX;
        player.motionY = motionY;
        player.motionZ = motionZ;
        player.move(MoverType.SELF, motionX, motionY, motionZ);
        player.motionX = 0.0D;
        player.motionY = 0.0D;
        player.motionZ = 0.0D;
        player.fallDistance = 0.0F;
    }

    private boolean isWaterAtFeet(EntityPlayer player) {
        BlockPos pos = new BlockPos(player.posX, player.posY + 0.1D, player.posZ);
        return player.world.getBlockState(pos).getMaterial() == Material.WATER;
    }

    private boolean canExitSwimming(EntityPlayer player) {
        float halfWidth = NORMAL_WIDTH / 2.0F;
        float height = player.isSneaking() ? SNEAK_HEIGHT : NORMAL_HEIGHT;
        AxisAlignedBB normalBox = new AxisAlignedBB(
                player.posX - halfWidth,
                player.posY,
                player.posZ - halfWidth,
                player.posX + halfWidth,
                player.posY + height,
                player.posZ + halfWidth
        );
        return player.world.getCollisionBoxes(player, normalBox).isEmpty();
    }

    private void ensureSafePosition(EntityPlayer player) {
        AxisAlignedBB bbox = player.getEntityBoundingBox();
        float height = player.isSneaking() ? SNEAK_HEIGHT : NORMAL_HEIGHT;
        for (int i = 1; i <= 20; i++) {
            double baseY = bbox.minY + i * 0.05;
            AxisAlignedBB target = new AxisAlignedBB(
                    bbox.minX,
                    baseY,
                    bbox.minZ,
                    bbox.minX + NORMAL_WIDTH,
                    baseY + height,
                    bbox.minZ + NORMAL_WIDTH
            );
            if (player.world.getCollisionBoxes(player, target).isEmpty()) {
                player.setPosition(player.posX, baseY, player.posZ);
                return;
            }
        }
    }

    private void applySwimmingSize(EntityPlayer player) {
        if (player.width == SWIM_WIDTH && player.height == SWIM_HEIGHT) return;
        player.width = SWIM_WIDTH;
        player.height = SWIM_HEIGHT;
        AxisAlignedBB bbox = player.getEntityBoundingBox();
        player.setEntityBoundingBox(new AxisAlignedBB(
                bbox.minX,
                bbox.minY,
                bbox.minZ,
                bbox.minX + SWIM_WIDTH,
                bbox.minY + SWIM_HEIGHT,
                bbox.minZ + SWIM_WIDTH
        ));
    }

    private void applyNormalSize(EntityPlayer player) {
        float height = player.isSneaking() ? SNEAK_HEIGHT : NORMAL_HEIGHT;
        if (player.width == NORMAL_WIDTH && player.height == height) return;
        player.width = NORMAL_WIDTH;
        player.height = height;
        AxisAlignedBB bbox = player.getEntityBoundingBox();
        player.setEntityBoundingBox(new AxisAlignedBB(
                bbox.minX,
                bbox.minY,
                bbox.minZ,
                bbox.minX + NORMAL_WIDTH,
                bbox.minY + height,
                bbox.minZ + NORMAL_WIDTH
        ));
    }

    private void resetMotionAndGround(EntityPlayer player) {
        player.motionX = 0.0D;
        player.motionY = 0.0D;
        player.motionZ = 0.0D;
        player.fallDistance = 0.0F;
        AxisAlignedBB feetBox = player.getEntityBoundingBox().offset(0, -0.05, 0);
        if (!player.world.getCollisionBoxes(player, feetBox).isEmpty()) {
            player.onGround = true;
        }
    }
}
