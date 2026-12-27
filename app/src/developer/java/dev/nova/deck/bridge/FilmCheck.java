package dev.nova.deck.bridge;

/** Developer build only: films the handheld screen for a few seconds from a plain shell, to test the recorder. */
public final class FilmCheck {
    public static void main(String[] args) throws Exception {
        android.os.Looper.prepareMainLooper();
        Object global = Class.forName("android.hardware.display.DisplayManagerGlobal").getMethod("getInstance").invoke(null);
        java.util.List<ScreenFilm.Source> screens = new java.util.ArrayList<>();
        for (int i = 2; i < args.length; i++) {
            Object info = global.getClass().getMethod("getDisplayInfo", int.class).invoke(global, Integer.parseInt(args[i]));
            Class<?> type = info.getClass();
            screens.add(new ScreenFilm.Source(Integer.parseInt(args[i]), type.getField("layerStack").getInt(info), type.getField("logicalWidth").getInt(info), type.getField("logicalHeight").getInt(info)));
        }
        ScreenFilm film = new ScreenFilm(args[0], screens);
        film.start();
        Thread.sleep(Long.parseLong(args[1]) * 1000);
        film.stop();
        System.out.println("frames " + film.frames() + ", file " + new java.io.File(args[0]).length() + " bytes");
        System.exit(0);
    }
}
