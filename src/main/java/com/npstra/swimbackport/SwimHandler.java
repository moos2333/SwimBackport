package com.npstra.swimbackport;

import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.util.math.AxisAlignedBB;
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
        float forward;
        float strafe;
        boolean jumping;
        boolean sneaking;
    }

    private final Map<EntityPlayer, SwimState> states = Collections.synchronizedMap(new WeakHashMap<EntityPlayer, SwimState>());
    private final Field isJumpingField;

    public SwimHandler() {
        Field field = null;
        try {
            field = ObfuscationReflectionHelper.findField(EntityLivingBase.class, "isJumping");
            field.setAccessible(true);
        } catch (Exception e) {
            field = null;
        }
        this.isJumpingField = field;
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
        states.remove(player);
        applyNormalSize(player);
        player.eyeHeight = NORMAL_EYE_HEIGHT;
        player.setNoGravity(false);
        player.setSprinting(false);
        resetMotionAndGround(player);
    }

    @SubscribeEvent
    public void onPlayerTickStart(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        EntityPlayer player = event.player;
        SwimState state = states.get(player);
        boolean sprinting = player.isSprinting();

        if (state == null && !sprinting) return;

        if (!canSwim(player, sprinting, player.isInsideOfMaterial(Material.WATER))) {
            if (state != null) exitSwimming(player, state);
            return;
        }

        if (state == null) {
            state = new SwimState();
            states.put(player, state);
            enterSwimming(player);
        }

        state.forward = player.moveForward;
        state.strafe = player.moveStrafing;
        state.jumping = false;
        if (isJumpingField != null) {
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
        applySwimMovement(player, state);
    }

    @SubscribeEvent
    public void onPlayerTickEnd(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        EntityPlayer player = event.player;
        if (states.get(player) == null) return;
        applySwimmingSize(player);
        player.eyeHeight = SWIM_EYE_HEIGHT;
    }

    private boolean canSwim(EntityPlayer player, boolean sprinting, boolean eyesInWater) {
        return eyesInWater && sprinting && !player.isOnLadder() && !player.noClip
                && !player.isSpectator() && player.isEntityAlive() && !player.isPlayerSleeping();
    }

    private void enterSwimming(EntityPlayer player) {
        applySwimmingSize(player);
        player.setSprinting(true);
    }

    private void exitSwimming(EntityPlayer player, SwimState state) {
        if (!canExitSwimming(player)) {
            ensureSafePosition(player);
        }
        applyNormalSize(player);
        player.eyeHeight = NORMAL_EYE_HEIGHT;
        player.setNoGravity(false);
        player.setSprinting(false);
        resetMotionAndGround(player);
        states.remove(player);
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

        IAttributeInstance swimSpeedAttr = player.getEntityAttribute(EntityLivingBase.SWIM_SPEED);
        float swimSpeedMultiplier = swimSpeedAttr != null ? (float) swimSpeedAttr.getAttributeValue() : 1.0F;
        int depthStrider = EnchantmentHelper.getMaxEnchantmentLevel(Enchantments.DEPTH_STRIDER, player);
        float depthStriderBonus = 1.0F + depthStrider * 0.333F;
        float finalSpeed = SWIM_SPEED * depthStriderBonus * swimSpeedMultiplier;

        float yawRad = player.rotationYaw * 0.017453292F;
        float pitchRad = player.rotationPitch * 0.017453292F;
        float cosYaw = MathHelper.cos(yawRad);
        float sinYaw = MathHelper.sin(yawRad);
        float cosPitch = MathHelper.cos(pitchRad);
        float sinPitch = MathHelper.sin(pitchRad);
        double forwardScale = forward * finalSpeed;
        double strafeScale = strafe * finalSpeed;

        double motionX = -(double) (sinYaw * cosPitch) * forwardScale + (double) cosYaw * strafeScale;
        double motionY = -(double) sinPitch * forwardScale;
        double motionZ = (double) (cosYaw * cosPitch) * forwardScale + (double) sinYaw * strafeScale;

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
        setSize(player, SWIM_WIDTH, SWIM_HEIGHT);
    }

    private void applyNormalSize(EntityPlayer player) {
        setSize(player, NORMAL_WIDTH, player.isSneaking() ? SNEAK_HEIGHT : NORMAL_HEIGHT);
    }

    private void setSize(EntityPlayer player, float width, float height) {
        if (player.width == width && player.height == height) return;
        player.width = width;
        player.height = height;
        AxisAlignedBB bbox = player.getEntityBoundingBox();
        player.setEntityBoundingBox(new AxisAlignedBB(
                bbox.minX,
                bbox.minY,
                bbox.minZ,
                bbox.minX + width,
                bbox.minY + height,
                bbox.minZ + width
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
