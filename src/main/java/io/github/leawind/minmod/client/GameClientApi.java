package io.github.leawind.minmod.client;

import io.github.leawind.inventory.event.SimpleEventEmitter;

public class GameClientApi {

  public static final SimpleEventEmitter<Void> ON_GAME_RENDERER_CLOSE = new SimpleEventEmitter<>();

  public static final SimpleEventEmitter<Void> ON_BEFORE_TRANSLUCENT = new SimpleEventEmitter<>();
  public static final SimpleEventEmitter<Void> ON_BEFORE_DEBUG_RENDER = new SimpleEventEmitter<>();

  static {
    ON_GAME_RENDERER_CLOSE.on(() -> CustomRenderPipeline.getInstance().close());

    ON_BEFORE_TRANSLUCENT.on(() -> {
    
//      CustomRenderPipeline.getInstance()
    
    });
    ON_BEFORE_DEBUG_RENDER.on(() -> {});
  }
}
