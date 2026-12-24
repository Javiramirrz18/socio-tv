package tv.socio.launcher;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;
import org.json.JSONObject;

/** Clima actual desde Open-Meteo (gratis, sin cuenta). Se refresca cada 30 minutos. */
final class Weather {
    private static String cachedCity = "", cached = "";
    private static long cachedAt;
    private static boolean busy;

    static synchronized void fetch(String city, Consumer<String> done) {
        if (city.equals(cachedCity) && System.currentTimeMillis() - cachedAt < 30 * 60000) {
            done.accept(cached);
            return;
        }
        if (busy) return;
        busy = true;
        new Thread(() -> {
            try {
                JSONObject geo = get("https://geocoding-api.open-meteo.com/v1/search?count=1&language=es&name="
                        + URLEncoder.encode(city, "UTF-8"));
                if (!geo.has("results")) {
                    done.accept("Ciudad no encontrada");
                    return;
                }
                JSONObject place = geo.getJSONArray("results").getJSONObject(0);
                JSONObject now = get("https://api.open-meteo.com/v1/forecast?current=temperature_2m,weather_code"
                        + "&latitude=" + place.getDouble("latitude")
                        + "&longitude=" + place.getDouble("longitude")).getJSONObject("current");
                String report = Math.round(now.getDouble("temperature_2m")) + "°  "
                        + describe(now.getInt("weather_code")) + " · " + place.getString("name");
                synchronized (Weather.class) {
                    cachedCity = city;
                    cached = report;
                    cachedAt = System.currentTimeMillis();
                }
                done.accept(report);
            } catch (Exception e) {
                done.accept("Clima no disponible");
            } finally {
                synchronized (Weather.class) { busy = false; }
            }
        }).start();
    }

    private static JSONObject get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(8000);
        c.setReadTimeout(8000);
        try (InputStream in = c.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
            return new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } finally {
            c.disconnect();
        }
    }

    private static String describe(int code) {
        if (code == 0) return "Despejado";
        if (code <= 2) return "Parcialmente nublado";
        if (code == 3) return "Nublado";
        if (code <= 48) return "Niebla";
        if (code <= 67) return "Lluvia";
        if (code <= 77) return "Nieve";
        if (code <= 82) return "Aguaceros";
        return "Tormenta";
    }
}
