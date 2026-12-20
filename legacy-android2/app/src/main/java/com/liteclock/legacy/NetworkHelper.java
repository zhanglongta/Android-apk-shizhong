package com.liteclock.legacy;

import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;

/**
 * Zero-dependency SNTP (UDP 123) time sync and HTTP weather/city search client for Android 2.3 (API 9).
 * Uses plain HTTP because Android 2.3 does not support modern TLS 1.2+.
 */
public final class NetworkHelper {

    public static final class City {
        public final String name;
        public final String admin;
        public final double lat;
        public final double lon;

        public City(String name, String admin, double lat, double lon) {
            this.name = name;
            this.admin = admin;
            this.lat = lat;
            this.lon = lon;
        }

        public String displayLabel() {
            return (admin != null && admin.length() > 0) ? (name + "  ·  " + admin) : name;
        }
    }

    private static final String[] NTP_HOSTS = {"ntp.aliyun.com", "pool.ntp.org", "time.apple.com"};
    private static final long OFFSET_1900_TO_1970 = ((365L * 70L) + 17L) * 24L * 60L * 60L;

    public static final City[] PRESET_CITIES = {
        new City("北京", "直辖市", 39.9042, 116.4074),
        new City("上海", "直辖市", 31.2304, 121.4737),
        new City("天津", "直辖市", 39.3434, 117.3616),
        new City("重庆", "直辖市", 29.4316, 106.9123),
        new City("石家庄", "河北", 38.0428, 114.5149),
        new City("太原", "山西", 37.8706, 112.5489),
        new City("呼和浩特", "内蒙古", 40.8426, 111.7492),
        new City("沈阳", "辽宁", 41.8057, 123.4315),
        new City("大连", "辽宁", 38.9140, 121.6147),
        new City("长春", "吉林", 43.8171, 125.3235),
        new City("哈尔滨", "黑龙江", 45.8038, 126.5350),
        new City("南京", "江苏", 32.0603, 118.7969),
        new City("苏州", "江苏", 31.2989, 120.5853),
        new City("无锡", "江苏", 31.4912, 120.3119),
        new City("杭州", "浙江", 30.2741, 120.1551),
        new City("宁波", "浙江", 29.8683, 121.5440),
        new City("合肥", "安徽", 31.8206, 117.2272),
        new City("福州", "福建", 26.0745, 119.2965),
        new City("厦门", "福建", 24.4798, 118.0894),
        new City("南昌", "江西", 28.6829, 115.8582),
        new City("济南", "山东", 36.6512, 117.1201),
        new City("青岛", "山东", 36.0671, 120.3826),
        new City("郑州", "河南", 34.7466, 113.6253),
        new City("武汉", "湖北", 30.5928, 114.3055),
        new City("长沙", "湖南", 28.2282, 112.9388),
        new City("广州", "广东", 23.1291, 113.2644),
        new City("深圳", "广东", 22.5431, 114.0579),
        new City("东莞", "广东", 23.0207, 113.7518),
        new City("佛山", "广东", 23.0215, 113.1214),
        new City("珠海", "广东", 22.2710, 113.5767),
        new City("南宁", "广西", 22.8170, 108.3665),
        new City("海口", "海南", 20.0440, 110.1999),
        new City("三亚", "海南", 18.2528, 109.5119),
        new City("成都", "四川", 30.5728, 104.0668),
        new City("贵阳", "贵州", 26.6470, 106.6302),
        new City("昆明", "云南", 24.8801, 102.8329),
        new City("拉萨", "西藏", 29.6525, 91.1721),
        new City("西安", "陕西", 34.3416, 108.9398),
        new City("兰州", "甘肃", 36.0611, 103.8343),
        new City("西宁", "青海", 36.6171, 101.7782),
        new City("银川", "宁夏", 38.4872, 106.2309),
        new City("乌鲁木齐", "新疆", 43.8256, 87.6168),
        new City("香港", "特别行政区", 22.3193, 114.1694),
        new City("澳门", "特别行政区", 22.1987, 113.5439),
        new City("台北", "台湾", 25.0330, 121.5654)
    };

    private NetworkHelper() {}

    /** Returns NTP offset in ms, or null on failure. */
    public static Long fetchNtpOffsetMs() {
        for (int i = 0; i < NTP_HOSTS.length; i++) {
            DatagramSocket socket = null;
            try {
                socket = new DatagramSocket();
                socket.setSoTimeout(3500);
                InetAddress addr = InetAddress.getByName(NTP_HOSTS[i]);
                byte[] buf = new byte[48];
                buf[0] = 0x1B;
                long reqTime = System.currentTimeMillis();
                long reqTick = SystemClock.elapsedRealtime();
                writeTs(buf, 40, reqTime);

                socket.send(new DatagramPacket(buf, buf.length, addr, 123));
                DatagramPacket resp = new DatagramPacket(buf, buf.length);
                socket.receive(resp);

                long respTick = SystemClock.elapsedRealtime();
                long respTime = reqTime + (respTick - reqTick);
                long t1 = readTs(buf, 24);
                long t2 = readTs(buf, 32);
                long t3 = readTs(buf, 40);
                return ((t2 - t1) + (t3 - respTime)) / 2L;
            } catch (Exception ignored) {
                // try next host
            } finally {
                if (socket != null) socket.close();
            }
        }
        return null;
    }

    /** Searches preset cities locally and supplements with online Open-Meteo HTTP geocoding. */
    public static List<City> searchCities(String query) {
        String trimmed = query == null ? "" : query.trim();
        List<City> out = new ArrayList<City>();
        if (trimmed.length() == 0) {
            for (int i = 0; i < PRESET_CITIES.length; i++) out.add(PRESET_CITIES[i]);
            return out;
        }
        String lower = trimmed.toLowerCase();
        for (int i = 0; i < PRESET_CITIES.length; i++) {
            City c = PRESET_CITIES[i];
            if (c.name.toLowerCase().contains(lower) || c.admin.toLowerCase().contains(lower)) {
                out.add(c);
            }
        }

        HttpURLConnection conn = null;
        BufferedReader reader = null;
        try {
            String encoded = URLEncoder.encode(trimmed, "UTF-8");
            String urlStr = "http://geocoding-api.open-meteo.com/v1/search?name=" + encoded + "&count=15&language=zh&format=json";
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(5000);
            conn.setReadTimeout(5000);
            if (conn.getResponseCode() >= 200 && conn.getResponseCode() < 300) {
                reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                JSONObject root = new JSONObject(sb.toString());
                JSONArray arr = root.optJSONArray("results");
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        String name = o.optString("name", "");
                        if (name.length() == 0) continue;
                        String a1 = o.optString("admin1", "");
                        String country = o.optString("country", "");
                        String admin = a1.length() > 0 && country.length() > 0 ? (a1 + " · " + country)
                            : (a1.length() > 0 ? a1 : country);
                        out.add(new City(name, admin, o.optDouble("latitude", 0), o.optDouble("longitude", 0)));
                    }
                }
            }
        } catch (Exception ignored) {
            // keep local matches
        } finally {
            try { if (reader != null) reader.close(); } catch (Exception ignored) {}
            if (conn != null) conn.disconnect();
        }
        return out;
    }

    /** Fetches weather summary string via plain HTTP Open-Meteo (no TLS 1.2 needed on Android 2.3). */
    public static String fetchWeatherText(String city, double lat, double lon) {
        HttpURLConnection conn = null;
        BufferedReader reader = null;
        try {
            String urlStr = "http://api.open-meteo.com/v1/forecast?latitude=" + lat
                + "&longitude=" + lon
                + "&current_weather=true&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1";
            conn = (HttpURLConnection) new URL(urlStr).openConnection();
            conn.setRequestMethod("GET");
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(6000);
            if (conn.getResponseCode() < 200 || conn.getResponseCode() >= 300) return null;

            reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) sb.append(line);

            JSONObject root = new JSONObject(sb.toString());
            JSONObject cw = root.getJSONObject("current_weather");
            int temp = (int) Math.round(cw.optDouble("temperature", 0));
            int code = cw.optInt("weathercode", 0);
            JSONObject daily = root.optJSONObject("daily");
            String range = "";
            if (daily != null) {
                JSONArray mins = daily.optJSONArray("temperature_2m_min");
                JSONArray maxs = daily.optJSONArray("temperature_2m_max");
                if (mins != null && maxs != null && mins.length() > 0 && maxs.length() > 0) {
                    int minT = (int) Math.round(mins.optDouble(0, temp));
                    int maxT = (int) Math.round(maxs.optDouble(0, temp));
                    range = "  (" + minT + "°~" + maxT + "°)";
                }
            }
            return city + "  " + wmoText(code) + "  " + temp + "°C" + range;
        } catch (Exception ignored) {
            return null;
        } finally {
            try { if (reader != null) reader.close(); } catch (Exception ignored) {}
            if (conn != null) conn.disconnect();
        }
    }

    private static String wmoText(int code) {
        if (code == 0 || code == 1) return "晴";
        if (code == 2) return "多云";
        if (code == 3) return "阴";
        if (code == 45 || code == 48) return "雾";
        if ((code >= 51 && code <= 67) || (code >= 80 && code <= 82)) return "雨";
        if ((code >= 71 && code <= 77) || code == 85 || code == 86) return "雪";
        if (code >= 95) return "雷雨";
        return "多云";
    }

    private static long read32(byte[] buf, int off) {
        long b0 = buf[off] & 0xFFL;
        long b1 = buf[off + 1] & 0xFFL;
        long b2 = buf[off + 2] & 0xFFL;
        long b3 = buf[off + 3] & 0xFFL;
        return (b0 << 24) + (b1 << 16) + (b2 << 8) + b3;
    }

    private static long readTs(byte[] buf, int off) {
        long sec = read32(buf, off);
        long frac = read32(buf, off + 4);
        return ((sec - OFFSET_1900_TO_1970) * 1000L) + ((frac * 1000L) / 0x100000000L);
    }

    private static void writeTs(byte[] buf, int off, long timeMs) {
        long sec = timeMs / 1000L;
        long ms = timeMs - sec * 1000L;
        sec += OFFSET_1900_TO_1970;
        buf[off++] = (byte) (sec >> 24);
        buf[off++] = (byte) (sec >> 16);
        buf[off++] = (byte) (sec >> 8);
        buf[off++] = (byte) sec;
        long frac = (ms * 0x100000000L) / 1000L;
        buf[off++] = (byte) (frac >> 24);
        buf[off++] = (byte) (frac >> 16);
        buf[off++] = (byte) (frac >> 8);
        buf[off] = (byte) (Math.random() * 255.0);
    }
}
