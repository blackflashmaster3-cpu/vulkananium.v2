package dev.seedgen;

import java.util.ArrayList;
import java.util.List;

/** Pure Java, so it can be tested without Minecraft. Versions are null when missing. */
public final class Requirements {
    public static List<String> check(int java, String mc, String loader, String api) {
        List<String> errors = new ArrayList<>();
        if (java != 25) errors.add("Java 25 required, found " + java);
        if (!"26.3".equals(mc)) errors.add("Minecraft 26.3 required, found " + mc);
        if (!atLeast(loader, "0.19.5")) errors.add("Fabric Loader 0.19.5+ required, found " + loader);
        if (!atLeast(api, "0.160.5")) errors.add("Fabric API 0.160.5+ required, found " + api);
        return errors;
    }

    static boolean atLeast(String have, String want) {
        if (have == null) return false;
        String[] a = have.split("[+-]")[0].split("\\."), b = want.split("\\.");
        try {
            for (int i = 0; i < Math.max(a.length, b.length); i++) {
                int x = i < a.length ? Integer.parseInt(a[i]) : 0;
                int y = i < b.length ? Integer.parseInt(b[i]) : 0;
                if (x != y) return x > y;
            }
        } catch (NumberFormatException e) {
            return false;
        }
        return true;
    }
}
