package com.sonora.player;

import androidx.media3.common.C;
import androidx.media3.common.audio.BaseAudioProcessor;
import java.nio.ByteBuffer;

/** Five cascaded peaking biquads, with independent delay lines for each channel. */
@androidx.media3.common.util.UnstableApi
public final class PlaybackAudioProcessor extends BaseAudioProcessor {
  private static final int[] FREQUENCIES = {60, 230, 910, 3600, 14000};
  private static final double EPSILON = 1e-6;
  private volatile double[] requested = new double[5];
  private double[] applied;
  private final double[][] coefficients = new double[5][5];
  private double[][] delays;
  private volatile double targetGain = 1;
  private volatile boolean autoLevel;
  private volatile boolean visualizadorActivo;
  private volatile boolean karaokeActivo;
  private volatile double factorCentroKaraoke = 0.15;
  private volatile float[] nivelesVisualizador = new float[BANDAS_VISUALIZADOR];
  private static final int BANDAS_VISUALIZADOR = 24;
  private boolean eqActive;
  private double gain = 1, power;
  private double smoothing, averaging;

  public void setKaraoke(boolean activo) {
    karaokeActivo = activo;
  }

  public boolean isKaraokeActivo() {
    return karaokeActivo;
  }

  public void setVisualizadorActivo(boolean activo) {
    visualizadorActivo = activo;
    if (!activo) {
      nivelesVisualizador = new float[BANDAS_VISUALIZADOR];
    }
  }

  public float[] getNivelesVisualizador() {
    return nivelesVisualizador;
  }

  private void actualizarVisualizador(ByteBuffer pcm, int canales) {
    if (!visualizadorActivo || canales <= 0) return;
    int totalMuestras = pcm.remaining() / 2;
    int totalFrames = totalMuestras / canales;
    if (totalFrames < BANDAS_VISUALIZADOR) return;
    float[] anteriores = nivelesVisualizador;
    float[] nuevos = new float[BANDAS_VISUALIZADOR];
    int framesPorBanda = Math.max(1, totalFrames / BANDAS_VISUALIZADOR);
    int inicio = pcm.position();
    for (int b = 0; b < BANDAS_VISUALIZADOR; b++) {
      double suma = 0;
      int cuenta = 0;
      int desde = b * framesPorBanda;
      int hasta = Math.min(totalFrames, desde + framesPorBanda);
      for (int f = desde; f < hasta; f += 2) {
        int idx = inicio + f * canales * 2;
        if (idx + 1 >= pcm.limit()) break;
        short s = pcm.getShort(idx);
        suma += s * (double) s;
        cuenta++;
      }
      float rms = cuenta > 0 ? (float) (Math.sqrt(suma / cuenta) / 18000.0) : 0f;
      float nivel = Math.max(0f, Math.min(1f, rms));
      float previo = anteriores[b];
      nuevos[b] = nivel > previo ? previo * 0.35f + nivel * 0.65f : previo * 0.80f + nivel * 0.20f;
    }
    nivelesVisualizador = nuevos;
  }

  /** ReplayGain in dB, or slow RMS levelling when tags are unavailable. */
  public void setNormalization(double db, boolean automatic) {
    targetGain = Double.isFinite(db) ? Math.pow(10, Math.min(9, Math.max(-24, db)) / 20) : 1;
    autoLevel = automatic;
  }

  public void setBands(double[] gains) {
    requested = gains.clone();
  }

  @Override
  protected AudioFormat onConfigure(AudioFormat format) {
    return format.encoding == C.ENCODING_PCM_16BIT ? format : AudioFormat.NOT_SET;
  }

  @Override
  protected void onFlush() {
    applied = null;
    eqActive = false;
    gain = targetGain;
    power = 0;
    smoothing = 1 - Math.exp(-1.0 / Math.max(1, inputAudioFormat.sampleRate * .25));
    averaging = 1 - Math.exp(-1.0 / Math.max(1, inputAudioFormat.sampleRate * .7));
    delays = new double[Math.max(0, inputAudioFormat.channelCount)][10];
  }

  private void update(double[] gains) {
    boolean active = false;
    for (int i = 0; i < 5; i++) {
      if (Math.abs(gains[i]) > EPSILON) {
        active = true;
        break;
      }
    }
    if (!active) {
      if (eqActive && delays != null) {
        for (double[] delay : delays) {
          java.util.Arrays.fill(delay, 0.0);
        }
      }
      eqActive = false;
      applied = gains;
      return;
    }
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
    eqActive = true;
    applied = gains;
  }

  @Override
  public void queueInput(ByteBuffer input) {
    if (!input.hasRemaining()) {
      return;
    }
    ByteBuffer out = replaceOutputBuffer(input.remaining());
    double[] gains = requested;
    if (gains != applied) update(gains);
    boolean normActive =
        autoLevel || Math.abs(targetGain - 1) > EPSILON || Math.abs(gain - 1) > EPSILON;
    if (!eqActive && !normActive && !karaokeActivo) {
      if (power != 0) power = 0;
      if (visualizadorActivo) {
        actualizarVisualizador(input, delays != null ? delays.length : 1);
      }
      out.put(input);
      out.flip();
      return;
    }
    if (delays == null || delays.length == 0) {
      out.put(input);
      out.flip();
      return;
    }
    boolean aplicarKaraokeEstereo = karaokeActivo && delays.length == 2;
    double[] cuadro = aplicarKaraokeEstereo ? new double[2] : null;
    while (input.remaining() >= 2 * delays.length) {
      double goal = targetGain;
      if (autoLevel && power > 40000) {
        goal = Math.min(2, Math.max(.25, 4100 / Math.sqrt(power)));
      }
      gain += (goal - gain) * smoothing;
      double framePower = 0;
      if (aplicarKaraokeEstereo) {
        for (int ch = 0; ch < 2; ch++) {
          double sample = input.getShort();
          double[] delay = delays[ch];
          if (eqActive) {
            for (int i = 0; i < 5; i++) {
              double[] c = coefficients[i];
              double y = c[0] * sample + delay[2 * i];
              delay[2 * i] = c[1] * sample - c[3] * y + delay[2 * i + 1];
              delay[2 * i + 1] = c[2] * sample - c[4] * y;
              sample = y;
            }
          }
          cuadro[ch] = sample;
        }
        double centro = (cuadro[0] + cuadro[1]) * 0.5;
        double lado = (cuadro[0] - cuadro[1]) * 0.5;
        cuadro[0] = lado + centro * factorCentroKaraoke;
        cuadro[1] = -lado + centro * factorCentroKaraoke;
        for (int ch = 0; ch < 2; ch++) {
          double sample = cuadro[ch];
          framePower += sample * sample;
          sample *= gain;
          if ((gain > 1 || autoLevel) && Math.abs(sample) > 28000) {
            sample = Math.copySign(28000 + 4767 * Math.tanh((Math.abs(sample) - 28000) / 4767), sample);
          }
          out.putShort(
              (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(sample))));
        }
      } else {
        for (double[] delay : delays) {
          double sample = input.getShort();
          if (eqActive) {
            for (int i = 0; i < 5; i++) {
              double[] c = coefficients[i];
              double y = c[0] * sample + delay[2 * i];
              delay[2 * i] = c[1] * sample - c[3] * y + delay[2 * i + 1];
              delay[2 * i + 1] = c[2] * sample - c[4] * y;
              sample = y;
            }
          }
          framePower += sample * sample;
          sample *= gain;
          if ((gain > 1 || autoLevel) && Math.abs(sample) > 28000) {
            sample = Math.copySign(28000 + 4767 * Math.tanh((Math.abs(sample) - 28000) / 4767), sample);
          }
          out.putShort(
              (short) Math.max(Short.MIN_VALUE, Math.min(Short.MAX_VALUE, Math.round(sample))));
        }
      }
      power += (framePower / delays.length - power) * averaging;
    }
    out.flip();
    if (visualizadorActivo) {
      actualizarVisualizador(out, delays.length);
    }
  }
}
