package io.github.leawind.minmod.mixin;

import io.github.leawind.minmod.client.GameClientApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.state.LevelRenderState;
import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public class LevelRendererMixin {
  @Shadow @Final private Minecraft minecraft;
  @Shadow @Final private RenderBuffers renderBuffers;
  @Shadow @Final private LevelRenderState levelRenderState;
  @Shadow @Nullable private ClientLevel level;
  @Shadow @Final private SubmitNodeStorage submitNodeStorage;

  @Inject(
      method = "renderLevel",
      at =
          @At(
              value = "INVOKE",
              target =
                  "Lnet/minecraft/client/renderer/debug/DebugRenderer;emitGizmos(Lnet/minecraft/client/renderer/culling/Frustum;DDDF)V"))
  private void onBeforeDebugRender(CallbackInfo ci) {
    GameClientApi.ON_BEFORE_DEBUG_RENDER.emit();
  }
}
