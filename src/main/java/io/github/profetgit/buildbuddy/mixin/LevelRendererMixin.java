package io.github.profetgit.buildbuddy.mixin;

//? if >=26.1 {
import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.interaction.Interaction;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.profetgit.buildbuddy.platform.ShaderPacks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.gizmos.SimpleGizmoCollector;
import net.minecraft.util.Util;
import org.joml.Matrix4fStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
//? if >=26.3 {
import com.mojang.renderpearl.api.commands.RenderPass;
import java.util.Optional;
import java.util.OptionalDouble;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
//?}
//? if <26.3 {
/*import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import net.minecraft.client.DeltaTracker;
import org.joml.Matrix4fc;
import org.joml.Vector4f;
*///?}
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    @org.spongepowered.asm.mixin.Final
    private LevelRenderState levelRenderState;

    /**
     * The per-frame gizmo collector is open while the level renders, and its contents are finalised in submitFeatures:
     * outlines and handles are added just before that, after the placement has followed the camera for this frame. The
     * ghost is brought up to date right after (no pass is open yet), so every draw of the frame works from one state.
     */
    @Inject(method = "submitFeatures", at = @At("HEAD"))
    private void buildbuddy$interact(LevelRenderState state, SubmitNodeCollector collector, boolean renderOutline, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (ShaderPacks.inUse()) {
            try (Gizmos.TemporaryCollection ignored = Gizmos.withCollector(buildbuddy$late)) {
                Interaction.frame(mc, state.cameraRenderState);
            }
        } else {
            Interaction.frame(mc, state.cameraRenderState);
        }
        GhostRenderer.prepare(mc, state.cameraRenderState);
    }

    /**
     * The tools' gizmos while a shader pack is on: Iris keeps the depth of the always-on-top pass, composites over it (they
     * come out pale and the ghost covers some of them), so they go in after its final pass.
     */
    @Unique
    private final SimpleGizmoCollector buildbuddy$late = new SimpleGizmoCollector();
    @Unique
    private final SubmitNodeStorage buildbuddy$lateStorage = new SubmitNodeStorage();

    @Unique
    private boolean buildbuddy$submitLate(CameraRenderState camera) {
        List<SimpleGizmoCollector.GizmoInstance> gizmos = buildbuddy$late.drainGizmos();
        if (gizmos.isEmpty()) return false;
        DrawableGizmoPrimitives primitives = new DrawableGizmoPrimitives();
        long now = Util.getMillis();
        for (SimpleGizmoCollector.GizmoInstance g : gizmos) g.gizmo().emit(primitives, g.getAlphaMultiplier(now));
        primitives.submit(buildbuddy$lateStorage, camera, true);
        return true;
    }

    //? if >=26.3 {
    @Inject(method = "render", at = @At("RETURN"))
    private void buildbuddy$lateGizmos(CallbackInfo ci) {
        CameraRenderState camera = levelRenderState.cameraRenderState;
        if (!buildbuddy$submitLate(camera)) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.mul(camera.viewRotationMatrix);
        try (FeatureRenderDispatcher.PreparedFrame frame = mc.gameRenderer.featureRenderDispatcher().prepareFrame(buildbuddy$lateStorage);
             RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                 () -> "Build Buddy tools",
                 //? if >=26.4
                 //net.minecraft.client.renderer.RenderPassLayouts.COLOR_DEPTH,
                 main.getColorTextureView(), Optional.empty(), main.getDepthTextureView(), OptionalDouble.of(0.0))) {
            RenderSystem.bindDefaultUniforms(pass);
            frame.executeAlwaysOnTop(pass);
        } finally {
            stack.popMatrix();
        }
    }
    //?}

    //? if <26.3 {
    /*@Inject(method = "render", at = @At("RETURN"))
    private void buildbuddy$lateGizmos(GraphicsResourceAllocator allocator, DeltaTracker delta, boolean renderOutline, CameraRenderState camera,
                                       Matrix4fc modelView, GpuBufferSlice fog, Vector4f fogColor, boolean sky, CallbackInfo ci) {
        if (!buildbuddy$submitLate(camera)) return;
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.gameRenderer.mainRenderTarget();
        Matrix4fStack stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.mul(modelView);
        RenderSystem.setShaderFog(fog);
        RenderSystem.outputColorTextureOverride = main.getColorTextureView();
        RenderSystem.outputDepthTextureOverride = main.getDepthTextureView();
        RenderSystem.getDevice().createCommandEncoder().clearDepthTexture(main.getDepthTexture(), 0.0);
        try {
            mc.gameRenderer.featureRenderDispatcher().renderAllFeatures(buildbuddy$lateStorage);
        } finally {
            RenderSystem.outputColorTextureOverride = null;
            RenderSystem.outputDepthTextureOverride = null;
            stack.popMatrix();
        }
    }
    *///?}

    //? if >=26.3 {
    /**
     * The water is drawn after the translucent features and writes depth, so a ghost drawn after it is hidden below the
     * surface. The blocks that stand in water are drawn here instead, before the water, like a real translucent block.
     */
    @Inject(
        method = "executeClassicTransparency",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;executeTranslucent(Lcom/mojang/renderpearl/api/commands/RenderPass;)V")
    )
    //? if >=26.4 {
    /*private void buildbuddy$ghostInWater(ChunkSectionsToRender chunkSectionsToRender, ChunkSectionsToRender.ImprovedFogTextures fog, FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass, boolean waterMask, CallbackInfo ci) {
    *///?} else {
    private void buildbuddy$ghostInWater(ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame, RenderPass renderPass, CallbackInfo ci) {
    //?}
        GhostRenderer.drawEarly(renderPass);
    }

    /** With improved transparency the water goes in through its own passes: the blocks in water are drawn just before them. */
    @Inject(method = "executeOit", at = @At("HEAD"))
    //? if >=26.4 {
    /*private void buildbuddy$ghostInWaterOit(ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame, boolean waterMask, CallbackInfo ci) {
    *///?} else {
    private void buildbuddy$ghostInWaterOit(ChunkSectionsToRender chunkSectionsToRender, FeatureRenderDispatcher.PreparedFrame featureFrame, CallbackInfo ci) {
    //?}
        GhostRenderer.drawEarly(Minecraft.getInstance().gameRenderer.mainRenderTarget());
    }

    /**
     * The main pass has drawn terrain, entities and both transparency modes by the time the entity outline pass runs,
     * so the ghost goes in its own render pass here: the same for classic and improved transparency.
     */
    @Inject(method = "executeOutline", at = @At("HEAD"))
    private void buildbuddy$ghost(FeatureRenderDispatcher.PreparedFrame featureFrame, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget target = mc.gameRenderer.mainRenderTarget();
        GhostRenderer.render(mc, levelRenderState.cameraRenderState, target);
    }
    //?}
}
//?} elif >=1.21 {
/*import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.interaction.Interaction;
import io.github.profetgit.buildbuddy.old.CameraRenderState;
import io.github.profetgit.buildbuddy.old.Frame;
import io.github.profetgit.buildbuddy.old.Gizmos;
import io.github.profetgit.buildbuddy.platform.ShaderPacks;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    private Frustum cullingFrustum;

    /^* Before anything of the frame is drawn: the tools follow the camera and the ghost is brought up to date. ^/
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void buildbuddy$interact(DeltaTracker delta, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f view, Matrix4f projection, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        CameraRenderState cam = new CameraRenderState(camera.getPosition(), view, cullingFrustum);
        Frame.camera = cam;
        Gizmos.begin();
        Interaction.frame(mc, cam);
        GhostRenderer.prepare(mc, cam);
    }

    /^* The blocks that stand in water are drawn before the water is, so it blends over them like over real blocks. ^/
    @Inject(method = "renderLevel", at = {
        @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V", ordinal = 3),
        @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderSectionLayer(Lnet/minecraft/client/renderer/RenderType;DDDLorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V", ordinal = 5)
    })
    private void buildbuddy$ghostInWater(CallbackInfo ci) {
        if (ShaderPacks.inUse()) GhostRenderer.keepDepthBeforeWater();
        else GhostRenderer.drawEarly(Minecraft.getInstance().getMainRenderTarget());
    }

    /^* Terrain, entities, water and weather are done: the rest of the ghost goes over them. ^/
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderDebug(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/Camera;)V"))
    private void buildbuddy$ghost(CallbackInfo ci) {
        if (ShaderPacks.inUse()) return; // the pack's last pass would paint over it: it goes in after that (HudMixin)
        Minecraft mc = Minecraft.getInstance();
        GhostRenderer.render(mc, Frame.camera, mc.getMainRenderTarget());
    }
}
*///?} else {
/*import io.github.profetgit.buildbuddy.ghost.GhostRenderer;
import io.github.profetgit.buildbuddy.interaction.Interaction;
import io.github.profetgit.buildbuddy.old.CameraRenderState;
import io.github.profetgit.buildbuddy.old.Frame;
import io.github.profetgit.buildbuddy.old.Gizmos;
import io.github.profetgit.buildbuddy.platform.ShaderPacks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.culling.Frustum;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
    @Shadow
    private Frustum cullingFrustum;

    /^* Before anything of the frame is drawn: the tools follow the camera and the ghost is brought up to date. ^/
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void buildbuddy$interact(PoseStack pose, float partial, long limit, boolean outline, Camera camera, GameRenderer renderer, LightTexture light, Matrix4f projection, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        CameraRenderState cam = new CameraRenderState(camera.getPosition(), pose.last().pose(), cullingFrustum);
        Frame.camera = cam;
        Gizmos.begin();
        Interaction.frame(mc, cam);
        GhostRenderer.prepare(mc, cam);
    }

    /^* The blocks that stand in water are drawn before the water is, so it blends over them like over real blocks. ^/
    @Inject(method = "renderLevel", at = {
        @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderChunkLayer(Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/PoseStack;DDDLorg/joml/Matrix4f;)V", ordinal = 3),
        @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderChunkLayer(Lnet/minecraft/client/renderer/RenderType;Lcom/mojang/blaze3d/vertex/PoseStack;DDDLorg/joml/Matrix4f;)V", ordinal = 5)
    })
    private void buildbuddy$ghostInWater(CallbackInfo ci) {
        if (ShaderPacks.inUse()) GhostRenderer.keepDepthBeforeWater();
        else GhostRenderer.drawEarly(Minecraft.getInstance().getMainRenderTarget());
    }

    /^* Terrain, entities, water and weather are done: the rest of the ghost goes over them. ^/
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;renderDebug(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;Lnet/minecraft/client/Camera;)V"))
    private void buildbuddy$ghost(CallbackInfo ci) {
        if (ShaderPacks.inUse()) return; // the pack's last pass would paint over it: it goes in after that (HudMixin)
        Minecraft mc = Minecraft.getInstance();
        GhostRenderer.render(mc, Frame.camera, mc.getMainRenderTarget());
    }
}
*///?}
