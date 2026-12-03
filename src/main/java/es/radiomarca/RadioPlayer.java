package es.radiomarca;

import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLConnection;
import java.util.function.Consumer;

/** Reproduce un directo MP3 en un hilo aparte para no congelar el juego. */
public class RadioPlayer {
    private static final float VOLUMEN = 0.6f;
    private volatile Thread hilo;

    public boolean isPlaying() {
        return hilo != null;
    }

    public synchronized void start(String url, Consumer<String> alFallar) {
        Thread nuevo = new Thread(() -> reproducir(url, alFallar), "radio");
        nuevo.setDaemon(true);
        hilo = nuevo;
        nuevo.start();
    }

    public synchronized void stop() {
        hilo = null;
    }

    private void reproducir(String url, Consumer<String> alFallar) {
        Thread yo = Thread.currentThread();
        SourceDataLine salida = null;
        try {
            URLConnection conexion = abrir(url);

            try (InputStream entrada = new BufferedInputStream(conexion.getInputStream())) {
                Bitstream flujo = new Bitstream(entrada);
                Decoder decodificador = new Decoder();
                Header cabecera;
                while (hilo == yo && (cabecera = flujo.readFrame()) != null) {
                    SampleBuffer muestras = (SampleBuffer) decodificador.decodeFrame(cabecera, flujo);
                    if (salida == null) {
                        AudioFormat formato = new AudioFormat(muestras.getSampleFrequency(), 16,
                                muestras.getChannelCount(), true, false);
                        salida = AudioSystem.getSourceDataLine(formato);
                        salida.open(formato);
                        salida.start();
                    }
                    short[] datos = muestras.getBuffer();
                    int total = muestras.getBufferLength();
                    byte[] bytes = new byte[total * 2];
                    for (int i = 0; i < total; i++) {
                        int v = (int) (datos[i] * VOLUMEN);
                        bytes[i * 2] = (byte) v;
                        bytes[i * 2 + 1] = (byte) (v >> 8);
                    }
                    salida.write(bytes, 0, bytes.length);
                    flujo.closeFrame();
                }
            }
            if (hilo == yo) alFallar.accept("se ha cortado la emisión");
        } catch (Exception e) {
            if (hilo == yo) alFallar.accept(e.getClass().getSimpleName() + ": " + e.getMessage());
        } finally {
            if (salida != null) salida.close();
            synchronized (this) {
                if (hilo == yo) hilo = null;
            }
        }
    }

    /** Sigue las redirecciones, también de https a http (Java no lo hace solo). */
    private static URLConnection abrir(String url) throws IOException {
        URI destino = URI.create(url);
        for (int salto = 0; salto < 5; salto++) {
            URLConnection conexion = destino.toURL().openConnection();
            conexion.setConnectTimeout(10_000);
            conexion.setReadTimeout(10_000);
            conexion.setRequestProperty("User-Agent", "Mozilla/5.0");
            if (conexion instanceof HttpURLConnection http && http.getResponseCode() / 100 == 3) {
                String siguiente = http.getHeaderField("Location");
                if (siguiente != null) {
                    destino = destino.resolve(siguiente);
                    continue;
                }
            }
            return conexion;
        }
        throw new IOException("demasiadas redirecciones");
    }
}
