package dev.nova.deck.bridge;

import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLExt;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;
import android.os.SystemClock;
import android.util.Log;
import android.view.Surface;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Films one or two screens into one video. Android's own recorder knows only one screen at a time;
 * here every screen is mirrored into a texture and the graphics chip puts them together, the top
 * screen above the handheld one, straight into the video encoder. No picture passes the processor.
 */
final class ScreenFilm {
    /** A screen to film: its display, layer stack and size as it is seen. */
    static final class Source {
        final int display, stack, width, height;
        Source(int display, int stack, int width, int height) { this.display = display; this.stack = stack; this.width = width; this.height = height; }
    }

    private static final String TAG = "NovaDeckBridge", VERTEX = "attribute vec4 p;attribute vec4 c;uniform mat4 m;varying vec2 t;void main(){gl_Position=p;t=(m*c).xy;}",
            FRAGMENT = "#extension GL_OES_EGL_image_external : require\nprecision mediump float;varying vec2 t;uniform samplerExternalOES s;void main(){gl_FragColor=texture2D(s,t);}";
    private static final int FPS = 60;
    static final long LONGEST_MS = 60 * 60_000L;

    private final String path;
    private final List<Source> sources;
    private final HandlerThread thread = new HandlerThread("pockettweak-film");
    private final List<Tile> tiles = new ArrayList<>();
    private final CountDownLatch ready = new CountDownLatch(1), written = new CountDownLatch(1);
    private Handler handler;
    private MediaCodec codec;
    private Surface input;
    private EGLDisplay egl;
    private EGLContext context;
    private EGLSurface target;
    private int program, width, height;
    private long started, lastFrame;
    private volatile Exception failure;
    private volatile boolean stopping, running;
    private volatile int frames;

    private static final class Tile {
        Source source;
        int texture, x, y, w, h;
        SurfaceTexture picture;
        Surface surface;
        Object mirror;
        boolean fresh, seen;
        final float[] matrix = new float[16];
    }

    ScreenFilm(String path, List<Source> sources) {
        this.path = path;
        this.sources = sources;
    }

    /** {width, height, then x, y, w, h for every screen}: the last source at the bottom, all as wide as the widest. */
    static int[] layout(int[][] sizes) {
        int wide = 0;
        for (int[] size : sizes) wide = Math.max(wide, size[0]);
        wide = Math.min(1920, wide) & ~15;
        int[] result = new int[2 + sizes.length * 4];
        int y = 0;
        for (int i = 0; i < sizes.length; i++) {
            int tall = Math.round(sizes[i][1] * (wide / (float) sizes[i][0])) & ~1;
            result[2 + i * 4] = 0;
            result[3 + i * 4] = y;
            result[4 + i * 4] = wide;
            result[5 + i * 4] = tall;
            y += tall;
        }
        result[0] = wide;
        result[1] = y;
        return result;
    }

    boolean running() { return running; }
    int frames() { return frames; }

    void start() throws Exception {
        thread.start();
        handler = new Handler(thread.getLooper());
        handler.post(() -> {
            try { open(); running = true; } catch (Exception | LinkageError broken) {
                failure = broken instanceof Exception ? (Exception) broken : new IllegalStateException(broken);
                close();
            }
            ready.countDown();
        });
        if (!ready.await(4, TimeUnit.SECONDS)) { stopping = true; throw new IllegalStateException("The recorder did not start in time"); }
        if (failure != null) { thread.quitSafely(); throw failure; }
        Thread writer = new Thread(this::write, "pockettweak-film-writer");
        writer.start();
        handler.postDelayed(this::stopQuietly, LONGEST_MS);
    }

    private void open() throws Exception {
        int[][] sizes = new int[sources.size()][];
        for (int i = 0; i < sizes.length; i++) sizes[i] = new int[] {sources.get(i).width, sources.get(i).height};
        int[] place = layout(sizes);
        width = place[0];
        height = place[1];
        MediaFormat format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height);
        format.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
        format.setInteger(MediaFormat.KEY_BIT_RATE, sources.size() > 1 ? 28_000_000 : 18_000_000);
        format.setInteger(MediaFormat.KEY_FRAME_RATE, FPS);
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2);
        // A still screen sends nothing new; the encoder repeats its last picture so the video keeps its length.
        format.setLong(MediaFormat.KEY_REPEAT_PREVIOUS_FRAME_AFTER, 100_000);
        codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC);
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
        input = codec.createInputSurface();
        codec.start();
        openGl();
        for (int i = 0; i < sources.size(); i++) {
            Tile tile = new Tile();
            tile.source = sources.get(i);
            tile.x = place[2 + i * 4];
            tile.y = place[3 + i * 4];
            tile.w = place[4 + i * 4];
            tile.h = place[5 + i * 4];
            int[] id = new int[1];
            GLES20.glGenTextures(1, id, 0);
            tile.texture = id[0];
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tile.texture);
            for (int wrap : new int[] {GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_TEXTURE_WRAP_T}) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, wrap, GLES20.GL_CLAMP_TO_EDGE);
            for (int filter : new int[] {GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_TEXTURE_MAG_FILTER}) GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, filter, GLES20.GL_LINEAR);
            tile.picture = new SurfaceTexture(tile.texture);
            tile.picture.setDefaultBufferSize(tile.source.width, tile.source.height);
            tile.picture.setOnFrameAvailableListener(t -> { tile.fresh = true; draw(); }, handler);
            tile.surface = new Surface(tile.picture);
            tiles.add(tile);
            tile.mirror = mirror(tile.source, tile.surface);
        }
        started = SystemClock.elapsedRealtimeNanos();
    }

    private void openGl() {
        egl = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        int[] version = new int[2], count = new int[1];
        EGL14.eglInitialize(egl, version, 0, version, 1);
        EGLConfig[] configs = new EGLConfig[1];
        int[] wanted = {EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT, 0x3142 /* recordable */, 1, EGL14.EGL_NONE};
        if (!EGL14.eglChooseConfig(egl, wanted, 0, configs, 0, 1, count, 0) || count[0] == 0) throw new IllegalStateException("No graphics mode for recording");
        context = EGL14.eglCreateContext(egl, configs[0], EGL14.EGL_NO_CONTEXT, new int[] {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE}, 0);
        target = EGL14.eglCreateWindowSurface(egl, configs[0], input, new int[] {EGL14.EGL_NONE}, 0);
        if (!EGL14.eglMakeCurrent(egl, target, target, context)) throw new IllegalStateException("The recorder has no graphics context");
        program = GLES20.glCreateProgram();
        for (int i = 0; i < 2; i++) {
            int shader = GLES20.glCreateShader(i == 0 ? GLES20.GL_VERTEX_SHADER : GLES20.GL_FRAGMENT_SHADER);
            GLES20.glShaderSource(shader, i == 0 ? VERTEX : FRAGMENT);
            GLES20.glCompileShader(shader);
            GLES20.glAttachShader(program, shader);
        }
        GLES20.glLinkProgram(program);
        int[] linked = new int[1];
        GLES20.glGetProgramiv(program, GLES20.GL_LINK_STATUS, linked, 0);
        if (linked[0] == 0) throw new IllegalStateException("Recorder shader: " + GLES20.glGetProgramInfoLog(program));
        GLES20.glUseProgram(program);
        for (int i = 0; i < 2; i++) {
            FloatBuffer corners = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer();
            corners.put(i == 0 ? new float[] {-1, -1, 1, -1, -1, 1, 1, 1} : new float[] {0, 0, 1, 0, 0, 1, 1, 1}).position(0);
            int at = GLES20.glGetAttribLocation(program, i == 0 ? "p" : "c");
            GLES20.glEnableVertexAttribArray(at);
            GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 0, corners);
        }
    }

    private void draw() {
        if (stopping || !running && ready.getCount() == 0) return;
        long now = SystemClock.elapsedRealtimeNanos();
        for (Tile tile : tiles)
            if (tile.fresh) {
                tile.fresh = false;
                tile.seen = true;
                tile.picture.updateTexImage();
                tile.picture.getTransformMatrix(tile.matrix);
            }
        // Two screens would otherwise double the pace.
        if (now - lastFrame < 1_000_000_000L / (FPS + 8)) {
            handler.removeCallbacks(late);
            handler.postDelayed(late, 8);
            return;
        }
        paint(now);
    }

    private final Runnable late = () -> { if (!stopping && running) paint(SystemClock.elapsedRealtimeNanos()); };

    private void paint(long now) {
        lastFrame = now;
        GLES20.glClearColor(0, 0, 0, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);
        for (Tile tile : tiles) {
            if (!tile.seen) continue;
            GLES20.glViewport(tile.x, height - tile.y - tile.h, tile.w, tile.h);
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tile.texture);
            GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(program, "m"), 1, false, tile.matrix, 0);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
        }
        EGLExt.eglPresentationTimeANDROID(egl, target, now - started);
        EGL14.eglSwapBuffers(egl, target);
        frames++;
    }

    /** Asks Android for a live copy of a screen, first the direct way, then through the display service. */
    private static Object mirror(Source source, Surface surface) throws Exception {
        Exception first;
        try {
            Class<?> control = Class.forName("android.view.SurfaceControl");
            IBinder display = (IBinder) control.getMethod("createDisplay", String.class, boolean.class).invoke(null, "Pocket_Tweak film", false);
            control.getMethod("openTransaction").invoke(null);
            try {
                Rect area = new Rect(0, 0, source.width, source.height);
                control.getMethod("setDisplaySurface", IBinder.class, Surface.class).invoke(null, display, surface);
                control.getMethod("setDisplayProjection", IBinder.class, int.class, Rect.class, Rect.class).invoke(null, display, 0, area, area);
                control.getMethod("setDisplayLayerStack", IBinder.class, int.class).invoke(null, display, source.stack);
            } finally { control.getMethod("closeTransaction").invoke(null); }
            return display;
        } catch (Exception newer) { first = newer; }
        try {
            Method create = Class.forName("android.hardware.display.DisplayManager").getMethod("createVirtualDisplay", String.class, int.class, int.class, int.class, Surface.class);
            return create.invoke(null, "Pocket_Tweak film", source.width, source.height, source.display, surface);
        } catch (Exception second) {
            Log.w(TAG, "Screen copy refused", first);
            throw new IllegalStateException("Android refused a copy of screen " + source.display + ": " + cause(first) + " / " + cause(second));
        }
    }

    private static String cause(Throwable error) {
        Throwable inner = error.getCause() == null ? error : error.getCause();
        return inner.getClass().getSimpleName() + " " + inner.getMessage();
    }

    private void write() {
        MediaMuxer muxer = null;
        int track = -1;
        try {
            muxer = new MediaMuxer(path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long deadline = Long.MAX_VALUE;
            while (SystemClock.uptimeMillis() < deadline) {
                if (stopping && deadline == Long.MAX_VALUE) deadline = SystemClock.uptimeMillis() + 2500;
                int index = codec.dequeueOutputBuffer(info, 100_000);
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                } else if (index >= 0) {
                    ByteBuffer data = codec.getOutputBuffer(index);
                    boolean config = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0;
                    if (track >= 0 && !config && info.size > 0 && data != null) muxer.writeSampleData(track, data, info);
                    codec.releaseOutputBuffer(index, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break;
                }
            }
        } catch (Exception broken) {
            failure = broken;
            Log.w(TAG, "Recording stopped", broken);
        } finally {
            running = false;
            if (muxer != null) try { if (track >= 0) muxer.stop(); } catch (RuntimeException empty) { failure = empty; } finally { muxer.release(); }
            handler.post(this::close);
            written.countDown();
        }
    }

    private void stopQuietly() { try { stop(); } catch (Exception ignored) { /* already over */ } }

    /** Ends the video; it can be played once this returns. */
    void stop() throws Exception {
        if (!stopping) {
            stopping = true;
            handler.post(() -> {
                // The last picture once more, so a still end keeps its full length.
                if (frames > 0) try { paint(SystemClock.elapsedRealtimeNanos()); } catch (RuntimeException gone) { /* the video just ends earlier */ }
                try { codec.signalEndOfInputStream(); } catch (RuntimeException over) { /* the writer gives up by itself */ }
            });
        }
        if (Thread.currentThread() != thread && !written.await(4, TimeUnit.SECONDS)) throw new IllegalStateException("The video could not be finished");
        if (failure != null) throw failure;
    }

    private void close() {
        for (Tile tile : tiles) {
            try {
                if (tile.mirror instanceof IBinder) Class.forName("android.view.SurfaceControl").getMethod("destroyDisplay", IBinder.class).invoke(null, tile.mirror);
                else if (tile.mirror != null) tile.mirror.getClass().getMethod("release").invoke(tile.mirror);
            } catch (Exception gone) { Log.w(TAG, "Screen copy release", gone); }
            if (tile.surface != null) tile.surface.release();
            if (tile.picture != null) tile.picture.release();
        }
        tiles.clear();
        if (egl != null) {
            EGL14.eglMakeCurrent(egl, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT);
            if (target != null) EGL14.eglDestroySurface(egl, target);
            if (context != null) EGL14.eglDestroyContext(egl, context);
            egl = null;
        }
        if (codec != null) { try { codec.stop(); } catch (RuntimeException over) { /* not started */ } codec.release(); codec = null; }
        if (input != null) input.release();
        thread.quitSafely();
    }
}
