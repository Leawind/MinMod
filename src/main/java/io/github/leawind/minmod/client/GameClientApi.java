package io.github.leawind.minmod.client;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.leawind.inventory.event.SimpleEventEmitter;
import net.minecraft.client.renderer.state.LevelRenderState;

public class GameClientApi {

  public static final SimpleEventEmitter<Void> ON_GAME_RENDERER_CLOSE = new SimpleEventEmitter<>();

  public static final class RenderContext {
    public LevelRenderState renderState;
    public PoseStack matrices;

    public void prepare(LevelRenderState renderState, PoseStack matrices) {
      this.renderState = renderState;
      this.matrices = matrices;
    }

    public boolean isPresent() {
      return renderState == null || matrices == null;
    }
  }

  public static final SimpleEventEmitter<RenderContext> ON_BEFORE_TRANSLUCENT =
      new SimpleEventEmitter<>();
  public static final SimpleEventEmitter<RenderContext> ON_BEFORE_DEBUG_RENDER =
      new SimpleEventEmitter<>();

  static {
    ON_GAME_RENDERER_CLOSE.on(() -> CustomRenderPipeline.getInstance().close());

    ON_BEFORE_TRANSLUCENT.on(
        (context) -> {
          if (context.isPresent()) {
            return;
          }
          CustomRenderPipeline.getInstance().extractAndDrawWaypoint(context);
        });
  }
}
