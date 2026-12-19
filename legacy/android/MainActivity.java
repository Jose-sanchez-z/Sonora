package com.sonora.player;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
  @Override
  public void onCreate(Bundle state) {
    registerPlugin(SonoraPlugin.class);
    super.onCreate(state);
  }
}
