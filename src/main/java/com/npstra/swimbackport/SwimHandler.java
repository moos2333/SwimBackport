package com.npstra.swimbackport;

import net.minecraft.block.material.Material;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.MoverType;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Enchantments;
import net.minecraft.util.math.AxisAlignedBB;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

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

    private final Map<EntityPlayer, Boolean> swimmingStates = new WeakHashMap<>();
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
    public void onLivingUpdate(LivingEvent.LivingUpdateEvent event) {
        if (!(event.getEntityLiving() instanceof EntityPlayer)) {
            return;
        }
        EntityPlayer player = (EntityPlayer) event.getEntityLiving();
        handleSwimming(player);
    }

    private void handleSwimming(EntityPlayer player) {
        boolean headInWater = isEyeInWater(player);
        boolean shouldSwim = headInWater && player.isSprinting();

        if (!headInWater) {
            shouldSwim = false;
        }

        Boolean currentSwimObj = swimmingStates.get(player);
        boolean currentSwim = currentSwimObj != null && currentSwimObj;

        if (shouldSwim != currentSwim) {
            if (shouldSwim) {
                applySwimmingSize(player);
                player.setNoGravity(true);
            } else {
                applyNormalSize(player);
                player.setNoGravity(false);
                player.setSprinting(false);
                resetMotionAndGround(player);
                if (!canExitSwimming(player)) {
                    ensureSafePosition(player);
                }
            }
            swimmingStates.put(player, shouldSwim);
        } else {
            if (shouldSwim) {
                applySwimmingSize(player);
            } else {
                applyNormalSize(player);
            }
        }

        if (shouldSwim) {
            applySwimMotion(player);
        }
    }

    private boolean canExitSwimming(EntityPlayer player) {
        AxisAlignedBB swimBox = player.getEntityBoundingBox();
        AxisAlignedBB normalBox = new AxisAlignedBB(
                swimBox.minX,
                swimBox.minY,
                swimBox.minZ,
                swimBox.maxX,
                swimBox.minY + NORMAL_HEIGHT,
                swimBox.maxZ
        );
        return player.world.getCollisionBoxes(player, normalBox).isEmpty();
    }

    private boolean isEyeInWater(EntityPlayer player) {
        BlockPos eyePos = new BlockPos(player.posX, player.posY + player.getEyeHeight(), player.posZ);
        return player.world.getBlockState(eyePos).getMaterial() == Material.WATER;
    }

    private void applySwimmingSize(EntityPlayer player) {
        try {
            setSizeMethod.invoke(player, SWIM_WIDTH, SWIM_HEIGHT);
        } catch (Exception e) {
            e.printStackTrace();
        }
        player.eyeHeight = SWIM_EYE_HEIGHT;
        player.setPosition(player.posX, player.posY, player.posZ);
    }

    private void applyNormalSize(EntityPlayer player) {
        try {
            setSizeMethod.invoke(player, NORMAL_WIDTH, NORMAL_HEIGHT);
        } catch (Exception e) {
            e.printStackTrace();
        }
        player.eyeHeight = NORMAL_EYE_HEIGHT;
        player.setPosition(player.posX, player.posY, player.posZ);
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

    private void applySwimMotion(EntityPlayer player) {
        float forward = player.moveForward;
        float strafe = player.moveStrafing;
        player.moveForward = 0.0F;
        player.moveStrafing = 0.0F;

        int depthStrider = EnchantmentHelper.getMaxEnchantmentLevel(Enchantments.DEPTH_STRIDER, player);
        float speedBonus = 1.0F + depthStrider * 0.333F;
        float baseSpeed = player.isSprinting() ? SWIM_SPEED : BASE_SWIM_SPEED;
        float finalSpeed = baseSpeed * speedBonus;

        boolean jumping = false;
        try {
            jumping = isJumpingField.getBoolean(player);
        } catch (Exception ignored) {}

        Vec3d look = player.getLookVec();
        float yawRad = player.rotationYaw * 0.017453292F;
        float sin = MathHelper.sin(yawRad);
        float cos = MathHelper.cos(yawRad);
        Vec3d horizontalRight = new Vec3d(cos, 0, sin);

        Vec3d motionVec = Vec3d.ZERO;

        if (forward == 0.0F && strafe == 0.0F && !player.isSneaking() && !jumping) {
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

        if (player.isSneaking()) {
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
}