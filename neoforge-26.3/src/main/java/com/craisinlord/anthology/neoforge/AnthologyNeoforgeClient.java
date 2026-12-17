package com.craisinlord.anthology.neoforge;

import com.craisinlord.anthology.beam.client.BeamRenderTypes;
import com.craisinlord.anthology.boss.BossClock;
import com.craisinlord.anthology.boss.client.GroundMarkRenderer;
import com.craisinlord.anthology.gravity.GravityHooks;
import com.craisinlord.anthology.portal.client.PortalRollClientState;
import com.craisinlord.anthology.portal.client.PortalViewRenderer;
import com.craisinlord.anthology.registry.AnthologyEntities;
import com.craisinlord.anthology.slab.client.TurningSlabRenderer;
import com.craisinlord.anthology.shake.client.CameraShake;
import com.craisinlord.anthology.time.client.ClientTimeDilationTicker;
import com.craisinlord.anthology.time.client.TimeDilationFieldRenderer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterRenderPipelinesEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;

final class AnthologyNeoforgeClient {
    private AnthologyNeoforgeClient() {
    }

    static void init(IEventBus modEventBus) {
        GravityHooks.addCameraRollSource(PortalRollClientState::getRollDegrees);
        modEventBus.addListener(AnthologyNeoforgeClient::registerRenderers);
        modEventBus.addListener(AnthologyNeoforgeClient::registerRenderPipelines);
        NeoForge.EVENT_BUS.addListener(AnthologyNeoforgeClient::clientTick);
        NeoForge.EVENT_BUS.addListener(AnthologyNeoforgeClient::cameraAngles);
        NeoForge.EVENT_BUS.addListener(AnthologyNeoforgeClient::bossClockTick);
        NeoForge.EVENT_BUS.addListener(AnthologyNeoforgeClient::entityJoin);
        NeoForge.EVENT_BUS.addListener(AnthologyNeoforgeClient::entityLeave);
        NeoForge.EVENT_BUS.addListener(AnthologyNeoforgeClient::afterLevel);
    }

    private static void bossClockTick(ClientTickEvent.Pre event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            BossClock.tickClient(minecraft.level, minecraft.isPaused());
        }
    }

    private static void entityJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            GroundMarkRenderer.track(event.getEntity());
        }
    }

    private static void entityLeave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) {
            GroundMarkRenderer.untrack(event.getEntity());
        }
    }

    private static void afterLevel(RenderLevelStageEvent.AfterLevel event) {
        GroundMarkRenderer.render(event.getLevelRenderState().cameraRenderState,
                Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    private static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(AnthologyEntities.timeDilationField(), TimeDilationFieldRenderer::new);
        event.registerEntityRenderer(AnthologyEntities.turningSlab(), TurningSlabRenderer::new);
    }

    private static void clientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            ClientTimeDilationTicker.tick(minecraft.level);
        }
        CameraShake.tick();
        PortalRollClientState.tick(minecraft);
    }

    private static void registerRenderPipelines(RegisterRenderPipelinesEvent event) {
        PortalViewRenderer.pipelines().forEach(event::registerPipeline);
        event.registerPipeline(BeamRenderTypes.BEAM_PIPELINE);
        event.registerOitPipelineSet(BeamRenderTypes.BEAM_OIT_PIPELINES);
        GroundMarkRenderer.pipelines().forEach(event::registerPipeline);
    }

    static void sendToServer(CustomPacketPayload payload) {
        ClientPacketDistributor.sendToServer(payload);
    }

    private static void cameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            CameraShake.clear();
            return;
        }
        CameraShake.Angles angles = CameraShake.angles(event.getCamera().position(), (float) (minecraft.player.tickCount + event.getPartialTick()));
        if (angles != null) {
            event.setYaw(event.getYaw() + angles.yaw());
            event.setPitch(event.getPitch() + angles.pitch());
            event.setRoll(event.getRoll() + angles.roll());
        }
    }
}
