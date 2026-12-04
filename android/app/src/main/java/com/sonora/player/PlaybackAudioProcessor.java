package com.sonora.player;

import androidx.media3.common.C;
import androidx.media3.common.audio.BaseAudioProcessor;
import java.nio.ByteBuffer;

/** Five cascaded peaking biquads, with independent delay lines for each channel. */
final class PlaybackAudioProcessor extends BaseAudioProcessor {
  private static final int[] FREQUENCIES = {60, 230, 910, 3600, 14000};
  private volatile double[] requested = new double[5];
  private double[] applied;
  private final double[][] coefficients = new double[5][5];
  private double[][] delays;

  void setBands(double[] gains) {
    requested = gains.clone();
  }

  @Override
  protected AudioFormat onConfigure(AudioFormat format) {
    return format.encoding == C.ENCODING_PCM_16BIT ? format : AudioFormat.NOT_SET;
  }

  @Override
  protected void onFlush() {
    applied = null;
    delays = new double[Math.max(0, inputAudioFormat.channelCount)][10];
  }

  private void update(double[] gains) {
    for (int i = 0; i < 5; i++) {
      double w =
          2
              * Math.PI
              * Math.min(FREQUENCIES[i], inputAudioFormat.sampleRate * .46)
              / inputAudioFormat.sampleRate;
      double alpha = Math.sin(w) / 2, a = Math.pow(10, gains[i] / 40), norm = 1 + alpha / a;
      coefficients[i] =
          new double[] {
            (1 + alpha * a) / norm,
            -2 * Math.cos(w) / norm,
            (1 - alpha * a) / norm,
            -2 * Math.cos(w) / norm,
            (1 - alpha / a) / norm
          };
    }
    applied = gains;
  }

  @Override
  public void queueInput(ByteBuffer input) {
    ByteBuffer out = replaceOutputBuffer(input.remaining());
    double[] gains = requested;
    if (gains != applied) update(gains);
    while (input.remaining() >= 2 * delays.length) {
      for (double[] delay : delays) {
        double sample = input.getShort();
        for (int i = 0; i < 5; i++) {
          double[] c = coefficients[i];
          double y = c[0] * sample + delay[2 * i];
          delay[2 * i] = c[1] * sample - c[3] * y + delay[2 * i + 1];
          delay[2 * i + 1] = c[2] * sample - c[4] * y;
          sample = y;
        }
        out.putShort(
            (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(sample))));
      }
    }
    out.flip();
  }
}
