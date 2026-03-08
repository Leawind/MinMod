package io.github.leawind.minmod;

import com.mojang.logging.LogUtils;
import net.fabricmc.api.ModInitializer;
import org.slf4j.Logger;

@SuppressWarnings("unused")
public class MinMod implements ModInitializer {
  public static final String MOD_ID = "minmod";
  public static final String MOD_NAME = "MinMod";

  public static final Logger LOGGER = LogUtils.getLogger();

  @Override
  public void onInitialize() {
    LOGGER.info("Hello from {} ({})", MOD_NAME, MOD_ID);
  }
}
