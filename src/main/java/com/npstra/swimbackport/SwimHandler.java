package com.npstra.swimbackport;

import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.ai.attributes.IAttributeInstance;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.PlayerEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import java.util.WeakHashMap;

public class SwimHandler {
    private static final float SWIM_WIDTH = 0.6F;
    private static final float SWIM_HEIGHT = 0.6F;
    private static final float NORMAL_WIDTH = 0.6F;
    private static final float NORMAL_HEIGHT = 1.8F;
    private static final float SWIM_EYE_HEIGHT = 0.4F;
    private static final float NORMAL_EYE_HEIGHT = 1.62F;
    private static final float SWIM_SPEED = 0.28F;
    private static final float BASE_SWIM_SPEED = 0.18F;
    private static final float VERTICAL_SPEED = 0.04F;

    private static class SwimState {
        boolean swimming;
        float forward;
        float strafe;
        boolean jumping;
        boolean sneaking;
    }

    private final Map<EntityPlayer, SwimState> states = new WeakHashMap<>();
    private final Method setSizeMethod;
    private final Field isJumpingField;

    public SwimHandler() {
        try {
            this.setSizeMethod = Entity.class.getDeclaredMethod("setSize", float.class, float.class);
            this.setSizeMethod.setAccessible(true);
            this.isJumpingField = EntityLivingBase.class.getDeclaredField("isJumping");
            this.isJumpingField.setAccessible(true);
        } catch (Exception e) {
            throw new RuntimeException("Failed to initialize swimming reflection", e);
        }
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
        player.setNoGravity(false);
        player.setSprinting(false);
        resetMotionAndGround(player);
    }

    @SubscribeEvent
    public void onPlayerTickStart(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.START) return;
        EntityPlayer player = event.player;

        boolean inWater = player.isInsideOfMaterial(Material.WATER);
        boolean shouldSwim = inWater && player.isSprinting() && !player.isOnLadder() && !player.noClip;

        SwimState state = states.get(player);
        if (state == null) {
            state = new SwimState();
            states.put(player, state);
        }

        if (state.swimming && !inWater) {
            exitSwimming(player, state);
            return;
        }

        if (shouldSwim != state.swimming) {
            if (shouldSwim) {
                enterSwimming(player);
            } else if (state.swimming) {
                exitSwimming(player, state);
            }
            state.swimming = shouldSwim;
        }

        if (shouldSwim) {
            state.forward = player.moveForward;
            state.strafe = player.moveStrafing;
            try {
                state.jumping = isJumpingField.getBoolean(player);
            } catch (Exception ignored) {
                state.jumping = false;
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
        if (state != null && state.swimming) {
            if (player.width != SWIM_WIDTH || player.height != SWIM_HEIGHT) {
                applySwimmingSize(player);
            }
            player.eyeHeight = SWIM_EYE_HEIGHT;
        } else {
            if (player.width != NORMAL_WIDTH || player.height != NORMAL_HEIGHT) {
                applyNormalSize(player);
            }
            player.eyeHeight = NORMAL_EYE_HEIGHT;
        }
    }

    @SubscribeEvent
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) return;
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        SwimState state = states.get(player);
        if (state != null && state.swimming) {
            applySwimMovement(player, state);
        }
    }

    private void enterSwimming(EntityPlayer player) {
        applySwimmingSize(player);
        player.setNoGravity(true);
        player.setSprinting(true);
    }

    private void exitSwimming(EntityPlayer player, SwimState state) {
        if (!canExitSwimming(player)) {
            ensureSafePosition(player);
        }
        applyNormalSize(player);
        player.setNoGravity(false);
        player.setSprinting(false);
        resetMotionAndGround(player);
        state.swimming = false;
    }

    private void applySwimMovement(EntityPlayer player, SwimState state) {
        float forward = state.forward;
        float strafe = state.strafe;
        boolean jumping = state.jumping;
        boolean sneaking = state.sneaking;

        IAttributeInstance swimSpeedAttr = player.getAttributeMap().getAttributeInstanceByName("forge.swimSpeed");
        float swimSpeedMultiplier = (swimSpeedAttr != null) ? (float) swimSpeedAttr.getAttributeValue() : 1.0F;

        int depthStrider = EnchantmentHelper.getMaxEnchantmentLevel(Enchantments.DEPTH_STRIDER, player);
        float depthStriderBonus = 1.0F + depthStrider * 0.333F;

        float baseSpeed = player.isSprinting() ? SWIM_SPEED : BASE_SWIM_SPEED;
        float finalSpeed = baseSpeed * depthStriderBonus * swimSpeedMultiplier;

        Vec3d look = player.getLookVec();
        float yawRad = player.rotationYaw * 0.017453292F;
        float sin = MathHelper.sin(yawRad);
        float cos = MathHelper.cos(yawRad);
        Vec3d horizontalRight = new Vec3d(cos, 0, sin);

        Vec3d motionVec = Vec3d.ZERO;

        if (forward == 0.0F && strafe == 0.0F && !sneaking && !jumping) {
            player.motionX *= 0.9;
            player.motionZ *= 0.9;
            player.motionY = Math.max(player.motionY - 0.005, -0.5);
            player.move(MoverType.SELF, player.motionX, player.motionY, player.motionZ);
            player.motionX = 0.0D;
            player.motionY = 0.0D;
            player.motionZ = 0.0D;
            player.fallDistance = 0.0F;
            return;
        }

        motionVec = motionVec.add(look.scale(forward * finalSpeed));
        motionVec = motionVec.add(horizontalRight.scale(strafe * finalSpeed));

        if (sneaking) {
            motionVec = motionVec.add(0, -VERTICAL_SPEED, 0);
        } else if (jumping) {
            motionVec = motionVec.add(0, VERTICAL_SPEED, 0);
        } else {
            motionVec = motionVec.add(0, -0.005, 0);
        }

        player.motionX = motionVec.x;
        player.motionY = motionVec.y;
        player.motionZ = motionVec.z;
        player.move(MoverType.SELF, player.motionX, player.motionY, player.motionZ);
        player.motionX = 0.0D;
        player.motionY = 0.0D;
        player.motionZ = 0.0D;
        player.fallDistance = 0.0F;
    }

    private boolean canExitSwimming(EntityPlayer player) {
        float halfWidth = NORMAL_WIDTH / 2.0F;
        AxisAlignedBB normalBox = new AxisAlignedBB(
                player.posX - halfWidth,
                player.posY,
                player.posZ - halfWidth,
                player.posX + halfWidth,
                player.posY + NORMAL_HEIGHT,
                player.posZ + halfWidth
        );
        return player.world.getCollisionBoxes(player, normalBox).isEmpty();
    }

    private void ensureSafePosition(EntityPlayer player) {
        AxisAlignedBB bbox = player.getEntityBoundingBox();
        if (!player.world.getCollisionBoxes(player, bbox).isEmpty()) {
            for (int i = 0; i < 20; i++) {
                double offset = 0.05 + i * 0.05;
                AxisAlignedBB newBBox = bbox.offset(0, offset, 0);
                if (player.world.getCollisionBoxes(player, newBBox).isEmpty()) {
                    player.setPosition(player.posX, player.posY + offset, player.posZ);
                    return;
                }
                if (offset >= 1.0) break;
            }
            player.setPosition(player.posX, player.posY + 1.0, player.posZ);
        }
    }

    private void applySwimmingSize(EntityPlayer player) {
        try {
            setSizeMethod.invoke(player, SWIM_WIDTH, SWIM_HEIGHT);
        } catch (Exception e) {
            e.printStackTrace();
        }
        float half = SWIM_WIDTH / 2.0F;
        player.setEntityBoundingBox(new AxisAlignedBB(
                player.posX - half,
                player.posY,
                player.posZ - half,
                player.posX + half,
                player.posY + SWIM_HEIGHT,
                player.posZ + half
        ));
    }

    private void applyNormalSize(EntityPlayer player) {
        try {
            setSizeMethod.invoke(player, NORMAL_WIDTH, NORMAL_HEIGHT);
        } catch (Exception e) {
            e.printStackTrace();
        }
        float half = NORMAL_WIDTH / 2.0F;
        player.setEntityBoundingBox(new AxisAlignedBB(
                player.posX - half,
                player.posY,
                player.posZ - half,
                player.posX + half,
                player.posY + NORMAL_HEIGHT,
                player.posZ + half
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